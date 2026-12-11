package com.lsnls.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import javax.annotation.PostConstruct;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class DatabaseMigrationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseMigrationRunner.class);

    private final JdbcTemplate jdbcTemplate;

    @Value("${spring.datasource.url:jdbc:mysql://localhost:3306/lsnls}")
    private String datasourceUrl;

    public DatabaseMigrationRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    public void runMigrations() {
        try {
            final String schema = extractSchemaName(datasourceUrl);
            if (schema == null || schema.isEmpty()) {
                log.warn("[DB MIGRATION] No se pudo determinar el esquema a partir de la URL. Usando 'lsnls' por defecto.");
            }
            final String schemaName = (schema == null || schema.isEmpty()) ? "lsnls" : schema;

            // 1) programas.duracion_objetivo
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = ? AND TABLE_NAME = 'programas' AND COLUMN_NAME = 'duracion_objetivo'",
                    Integer.class,
                    schemaName
            );
            if (count != null && count == 0) {
                log.info("[DB MIGRATION] Añadiendo columna programas.duracion_objetivo ...");
                jdbcTemplate.execute("ALTER TABLE programas ADD COLUMN duracion_objetivo VARCHAR(255) DEFAULT '45m'");
                log.info("[DB MIGRATION] Columna programas.duracion_objetivo añadida correctamente.");
            } else {
                log.info("[DB MIGRATION] Columna programas.duracion_objetivo ya existe. No se realizan cambios.");
            }

            // 2) Configuración global de duración objetivo: migrar solo el valor antiguo por defecto.
            Integer configuracionCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM configuracion_global WHERE clave = 'DURACION_OBJETIVO_PROGRAMA'",
                    Integer.class);
            if (configuracionCount != null && configuracionCount == 0) {
                jdbcTemplate.update(
                    "INSERT INTO configuracion_global (clave, valor, descripcion, version) VALUES (?, ?, ?, 0)",
                    "DURACION_OBJETIVO_PROGRAMA", "45m",
                    "Duración objetivo por defecto para programas");
            } else {
                jdbcTemplate.update(
                    "UPDATE configuracion_global SET valor = '45m' "
                        + "WHERE clave = 'DURACION_OBJETIVO_PROGRAMA' AND valor = '1h 5m'");
            }

            // 3) programas.codigo y programas.notas
            Integer codigoCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = ? AND TABLE_NAME = 'programas' AND COLUMN_NAME = 'codigo'",
                    Integer.class, schemaName);
            if (codigoCount != null && codigoCount == 0) {
                jdbcTemplate.execute("ALTER TABLE programas ADD COLUMN codigo VARCHAR(32) NULL AFTER id");
            }
            jdbcTemplate.execute("UPDATE programas SET codigo = CAST(id AS CHAR) WHERE codigo IS NULL OR TRIM(codigo) = ''");

            Integer codigoIndexCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = ? AND TABLE_NAME = 'programas' AND INDEX_NAME = 'uk_programas_codigo'",
                    Integer.class, schemaName);
            if (codigoIndexCount != null && codigoIndexCount == 0) {
                jdbcTemplate.execute("ALTER TABLE programas ADD UNIQUE INDEX uk_programas_codigo (codigo)");
            }

            Integer notasCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = ? AND TABLE_NAME = 'programas' AND COLUMN_NAME = 'notas'",
                    Integer.class, schemaName);
            if (notasCount != null && notasCount == 0) {
                jdbcTemplate.execute("ALTER TABLE programas ADD COLUMN notas TEXT NULL");
            }

            // 4) Tabla de operaciones deshacibles (Ctrl+Z respaldado por backend)
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS operaciones_undo ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY, "
                    + "usuario_id BIGINT NOT NULL, "
                    + "tipo_operacion VARCHAR(64) NOT NULL, "
                    + "descripcion VARCHAR(500), "
                    + "datos_undo LONGTEXT NOT NULL, "
                    + "fecha_creacion datetime(6) NOT NULL, "
                    + "deshecha TINYINT(1) NOT NULL DEFAULT 0, "
                    + "INDEX idx_undo_usuario_fecha (usuario_id, fecha_creacion))");

            // 5) Concursantes: el estado inicial es grabado (ya no existe borrador)
            try {
                jdbcTemplate.update(
                    "UPDATE concursantes SET estado = 'grabado' "
                        + "WHERE estado IS NULL OR TRIM(estado) = '' OR LOWER(estado) = 'borrador'"
                );
            } catch (Exception e) {
                log.warn("[DB MIGRATION] No se pudo normalizar estado de concursantes: {}", e.getMessage());
            }

            // 6) Huecos fijos de cuestionario/combo en jornada
            migrarSlotJornada(schemaName, "jornadas_cuestionarios", "cuestionario_id");
            migrarSlotJornada(schemaName, "jornadas_combos", "combo_id");

            // 7) Slot PM1/PM2/PM3 de cada pregunta en el combo
            migrarPosicionCombo(schemaName);

            // 8) Pregunta usada en reciclaje parcial, persistida en el combo original
            migrarPreguntaUsadaCombo(schemaName);

            // 9) La tabla antigua tematicas pasa a tematicas_combos y se elimina
            migrarTematicasACombos();

            // 10) ENUM jornadas.estado con todos los valores actuales (lista, en_grabacion, …)
            migrarEnumEstadoJornada(schemaName);

            // 11) REC P1–P5 en concursantes (solo ADD COLUMN NULL; no toca filas existentes)
            migrarRecConcursantes(schemaName);

            // 12) Sobrantes 3709/7151 atrapados como usada tras reciclaje (idempotente)
            migrarLiberarSobrantesReciclaje3709();

            // 13) Pregunta nueva post-reciclaje en combo hijo (idempotente)
            migrarPreguntaNuevaCombo(schemaName);

        } catch (Exception e) {
            log.error("[DB MIGRATION] Error ejecutando migraciones: {}", e.getMessage(), e);
        }
    }

    /**
     * One-shot: 3709 y 7151 quedaron {@code usada} con enlace al combo hijo 916.
     * Pasan a aprobada+liberada (el junction puede permanecer; liberada permite reasignar).
     * 9618 no se toca (pregunta consumida del reciclaje).
     */
    private void migrarLiberarSobrantesReciclaje3709() {
        try {
            Integer pendientes = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM preguntas WHERE id IN (3709, 7151) "
                    + "AND (estado = 'usada' OR estado_disponibilidad = 'usada')",
                Integer.class);
            if (pendientes == null || pendientes == 0) {
                return;
            }
            int n = jdbcTemplate.update(
                "UPDATE preguntas SET "
                    + "estado = CASE WHEN estado = 'usada' THEN 'aprobada' ELSE estado END, "
                    + "estado_disponibilidad = 'liberada' "
                    + "WHERE id IN (3709, 7151) "
                    + "AND estado <> 'rechazada' "
                    + "AND (estado = 'usada' OR estado_disponibilidad = 'usada' "
                    + "OR estado_disponibilidad = 'disponible' OR estado_disponibilidad IS NULL)");
            log.info("[DB MIGRATION] Liberados {} sobrante(s) de reciclaje (3709/7151).", n);
        } catch (Exception e) {
            log.warn("[DB MIGRATION] No se pudieron liberar sobrantes 3709/7151: {}", e.getMessage());
        }
    }

    /**
     * Añade rec_p1..rec_p5 (TEXT NULL) a concursantes si faltan.
     * Nunca DROP/recrea; datos previos intactos. Si existían como VARCHAR corto, las amplía a TEXT.
     */
    private void migrarRecConcursantes(String schemaName) {
        String[] columnas = {"rec_p1", "rec_p2", "rec_p3", "rec_p4", "rec_p5"};
        for (String columna : columnas) {
            try {
                String dataType = null;
                try {
                    dataType = jdbcTemplate.queryForObject(
                            "SELECT DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS "
                                    + "WHERE TABLE_SCHEMA = ? AND TABLE_NAME = 'concursantes' AND COLUMN_NAME = ?",
                            String.class,
                            schemaName,
                            columna);
                } catch (Exception ignored) {
                    dataType = null;
                }
                if (dataType == null) {
                    log.info("[DB MIGRATION] Añadiendo concursantes.{} TEXT NULL ...", columna);
                    jdbcTemplate.execute(
                            "ALTER TABLE concursantes ADD COLUMN " + columna + " TEXT NULL");
                    log.info("[DB MIGRATION] Columna concursantes.{} añadida.", columna);
                } else if (!"text".equalsIgnoreCase(dataType)
                        && !"mediumtext".equalsIgnoreCase(dataType)
                        && !"longtext".equalsIgnoreCase(dataType)) {
                    log.info("[DB MIGRATION] Ampliando concursantes.{} a TEXT ...", columna);
                    jdbcTemplate.execute(
                            "ALTER TABLE concursantes MODIFY COLUMN " + columna + " TEXT NULL");
                }
            } catch (Exception e) {
                log.warn("[DB MIGRATION] No se pudo asegurar concursantes.{}: {}", columna, e.getMessage());
            }
        }
    }

    /**
     * Asegura que {@code jornadas.estado} admite preparacion/lista/en_grabacion/completada/archivada.
     * Sin esto, un ENUM antiguo puede hacer fallar o no persistir el paso a Lista.
     */
    private void migrarEnumEstadoJornada(String schemaName) {
        try {
            String columnType = jdbcTemplate.queryForObject(
                    "SELECT COLUMN_TYPE FROM INFORMATION_SCHEMA.COLUMNS "
                            + "WHERE TABLE_SCHEMA = ? AND TABLE_NAME = 'jornadas' AND COLUMN_NAME = 'estado'",
                    String.class,
                    schemaName);
            if (columnType == null) {
                log.warn("[DB MIGRATION] No se encontró jornadas.estado; se omite arreglo de ENUM.");
                return;
            }
            String tipo = columnType.toLowerCase();
            boolean completo = tipo.contains("'preparacion'")
                    && tipo.contains("'lista'")
                    && tipo.contains("'en_grabacion'")
                    && tipo.contains("'completada'")
                    && tipo.contains("'archivada'");
            if (completo) {
                log.info("[DB MIGRATION] ENUM jornadas.estado ya está completo. No se realizan cambios.");
                return;
            }
            log.info("[DB MIGRATION] Actualizando ENUM jornadas.estado (era: {}) ...", columnType);
            jdbcTemplate.execute(
                    "ALTER TABLE jornadas MODIFY estado "
                            + "ENUM('preparacion', 'lista', 'en_grabacion', 'completada', 'archivada') "
                            + "NOT NULL DEFAULT 'preparacion'");
            log.info("[DB MIGRATION] ENUM jornadas.estado actualizado correctamente.");
        } catch (Exception e) {
            log.warn("[DB MIGRATION] No se pudo actualizar ENUM jornadas.estado: {}", e.getMessage());
        }
    }

    private String extractSchemaName(String url) {
        try {
            // Ej: jdbc:mysql://localhost:3306/lsnls?params
            Pattern pattern = Pattern.compile("jdbc:mysql://[^/]+/([^?]+)");
            Matcher matcher = pattern.matcher(url);
            if (matcher.find()) {
                return matcher.group(1);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * Copia las filas de la tabla antigua {@code tematicas} a {@code tematicas_combos}
     * y elimina la tabla vieja. No hace nada si {@code tematicas} ya no existe.
     */
    private void migrarTematicasACombos() {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.tables "
                            + "WHERE table_schema = DATABASE() AND table_name = 'tematicas'",
                    Integer.class);
            if (count == null || count == 0) {
                return;
            }
            log.info("[DB MIGRATION] Copiando tematicas a tematicas_combos y eliminando la tabla antigua...");
            jdbcTemplate.execute(
                    "INSERT IGNORE INTO tematicas_combos (nombre, fecha_creacion, creacion_usuario_id, version) "
                            + "SELECT nombre, fecha_creacion, creacion_usuario_id, IFNULL(version, 0) FROM tematicas");
            jdbcTemplate.execute("DROP TABLE tematicas");
            log.info("[DB MIGRATION] Tabla tematicas eliminada. El catálogo queda en tematicas_combos.");
        } catch (Exception e) {
            log.warn("[DB MIGRATION] No se pudo migrar tematicas a tematicas_combos: {}", e.getMessage());
        }
    }

    private void migrarPreguntaUsadaCombo(String schemaName) {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'combos' AND COLUMN_NAME = 'pregunta_usada_id'",
                    Integer.class);
            if (count != null && count == 0) {
                log.info("[DB MIGRATION] Añadiendo columna combos.pregunta_usada_id (esquema {}) ...", schemaName);
                jdbcTemplate.execute("ALTER TABLE combos ADD COLUMN pregunta_usada_id BIGINT NULL");
                log.info("[DB MIGRATION] Columna combos.pregunta_usada_id añadida.");
            }
        } catch (Exception e) {
            log.warn("[DB MIGRATION] No se pudo añadir combos.pregunta_usada_id (se reintentará al reiniciar): {}",
                e.getMessage());
            return;
        }
        // El SET SESSION de un JdbcTemplate y el UPDATE del siguiente no comparten conexión:
        // el backfill seguía esperando el lock wait de 50s. Aquí van en la misma conexión,
        // con autocommit, y si no hay filas pendientes no se ejecuta ningún UPDATE.
        rellenarPreguntaUsadaPorFila();
    }

    private void rellenarPreguntaUsadaPorFila() {
        DataSource dataSource = jdbcTemplate.getDataSource();
        if (dataSource == null) {
            log.warn("[DB MIGRATION] Sin DataSource; se omite el relleno de combos.pregunta_usada_id.");
            return;
        }
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(true);
            int timeoutAnterior = 50;
            try (Statement leer = conn.createStatement();
                 ResultSet rs = leer.executeQuery("SELECT @@SESSION.innodb_lock_wait_timeout")) {
                if (rs.next() && rs.getInt(1) > 0) {
                    timeoutAnterior = rs.getInt(1);
                }
            } catch (SQLException e) {
                log.warn("[DB MIGRATION] No se pudo leer innodb_lock_wait_timeout; se omite el UPDATE: {}",
                    e.getMessage());
                return;
            }
            try (Statement session = conn.createStatement()) {
                session.execute("SET SESSION innodb_lock_wait_timeout = 2");
            } catch (SQLException e) {
                log.warn("[DB MIGRATION] No se ajustó el timeout; se omite el UPDATE de pregunta_usada_id: {}",
                    e.getMessage());
                return;
            }
            try {
                rellenarPreguntaUsadaEnConexion(conn);
            } finally {
                try (Statement session = conn.createStatement()) {
                    session.execute("SET SESSION innodb_lock_wait_timeout = " + timeoutAnterior);
                } catch (SQLException e) {
                    log.warn("[DB MIGRATION] No se pudo restaurar innodb_lock_wait_timeout: {}", e.getMessage());
                }
            }
        } catch (Exception e) {
            log.warn("[DB MIGRATION] No se pudo rellenar combos.pregunta_usada_id desde historial "
                    + "(el arranque sigue, sin transacción abierta): {}", e.getMessage());
        }
    }

    private void rellenarPreguntaUsadaEnConexion(Connection conn) throws SQLException {
        List<long[]> pendientes = new ArrayList<>();
        String consulta =
                "SELECT c.id, h.pregunta_usada_id "
                        + "FROM combos c "
                        + "INNER JOIN ("
                        + "  SELECT h1.combo_id, h1.pregunta_usada_id "
                        + "  FROM historial_jornadas h1 "
                        + "  INNER JOIN ("
                        + "    SELECT combo_id, MAX(fecha_asignacion) AS max_fecha "
                        + "    FROM historial_jornadas "
                        + "    WHERE pregunta_usada_id IS NOT NULL AND combo_id IS NOT NULL "
                        + "      AND notas LIKE 'RECICLAJE_PARCIAL_COMBO_PADRE:%' "
                        + "    GROUP BY combo_id"
                        + "  ) h2 ON h1.combo_id = h2.combo_id AND h1.fecha_asignacion = h2.max_fecha"
                        + ") h ON c.id = h.combo_id "
                        + "WHERE c.pregunta_usada_id IS NULL";
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(consulta)) {
            while (rs.next()) {
                long comboId = rs.getLong(1);
                long preguntaUsadaId = rs.getLong(2);
                if (comboId == 0 || rs.wasNull()) {
                    continue;
                }
                pendientes.add(new long[] { comboId, preguntaUsadaId });
            }
        }
        if (pendientes.isEmpty()) {
            log.info("[DB MIGRATION] combos.pregunta_usada_id ya está relleno. No se ejecuta UPDATE.");
            return;
        }
        log.info("[DB MIGRATION] Rellenando pregunta_usada_id en {} combo(s), timeout 2s por fila.",
            pendientes.size());
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE combos SET pregunta_usada_id = ? WHERE id = ? AND pregunta_usada_id IS NULL")) {
            for (long[] fila : pendientes) {
                ps.setLong(1, fila[1]);
                ps.setLong(2, fila[0]);
                ps.executeUpdate();
            }
        }
    }

    private void migrarPosicionCombo(String schemaName) {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = ? AND TABLE_NAME = 'combos_preguntas' AND COLUMN_NAME = 'posicion'",
                    Integer.class, schemaName);
            if (count != null && count == 0) {
                log.info("[DB MIGRATION] Añadiendo columna combos_preguntas.posicion ...");
                jdbcTemplate.execute("ALTER TABLE combos_preguntas ADD COLUMN posicion INT NULL");
            }
            jdbcTemplate.execute(
                    "UPDATE combos_preguntas SET posicion = 1 "
                            + "WHERE posicion IS NULL AND UPPER(TRIM(IFNULL(factor_multiplicacion,''))) IN ('2','X2')");
            jdbcTemplate.execute(
                    "UPDATE combos_preguntas SET posicion = 2 "
                            + "WHERE posicion IS NULL AND UPPER(TRIM(IFNULL(factor_multiplicacion,''))) IN ('3','X3')");
            jdbcTemplate.execute(
                    "UPDATE combos_preguntas SET posicion = 3 WHERE posicion IS NULL");
        } catch (Exception e) {
            log.warn("[DB MIGRATION] No se pudo migrar combos_preguntas.posicion: {}", e.getMessage());
        }
    }

    private void migrarSlotJornada(String schemaName, String tabla, String columnaId) {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ? AND COLUMN_NAME = 'slot'",
                    Integer.class, schemaName, tabla);
            if (count != null && count == 0) {
                log.info("[DB MIGRATION] Añadiendo columna {}.slot ...", tabla);
                jdbcTemplate.execute("ALTER TABLE " + tabla + " ADD COLUMN slot INT NULL");
            }
            List<Map<String, Object>> filas = jdbcTemplate.queryForList(
                    "SELECT jornada_id, " + columnaId + " AS elemento_id FROM " + tabla
                            + " WHERE slot IS NULL ORDER BY jornada_id, " + columnaId);
            Long jornadaActual = null;
            int n = 0;
            for (Map<String, Object> fila : filas) {
                Long jornadaId = ((Number) fila.get("jornada_id")).longValue();
                Long elementoId = ((Number) fila.get("elemento_id")).longValue();
                if (!jornadaId.equals(jornadaActual)) {
                    jornadaActual = jornadaId;
                    n = 0;
                }
                n++;
                jdbcTemplate.update(
                        "UPDATE " + tabla + " SET slot = ? WHERE jornada_id = ? AND " + columnaId + " = ?",
                        n, jornadaId, elementoId);
            }
            jdbcTemplate.execute("UPDATE " + tabla + " SET slot = 1 WHERE slot IS NULL");
        } catch (Exception e) {
            log.warn("[DB MIGRATION] No se pudo migrar {}.slot: {}", tabla, e.getMessage());
        }
    }

    /**
     * Columna combos.pregunta_nueva_id + backfill: en combos hijo de reciclaje parcial,
     * la pregunta del hijo que no está en el padre (la que se añadió al completar).
     */
    private void migrarPreguntaNuevaCombo(String schemaName) {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND TABLE_NAME = 'combos' AND COLUMN_NAME = 'pregunta_nueva_id'",
                    Integer.class);
            if (count != null && count == 0) {
                log.info("[DB MIGRATION] Añadiendo columna combos.pregunta_nueva_id (esquema {}) ...", schemaName);
                jdbcTemplate.execute("ALTER TABLE combos ADD COLUMN pregunta_nueva_id BIGINT NULL");
                log.info("[DB MIGRATION] Columna combos.pregunta_nueva_id añadida.");
            }
        } catch (Exception e) {
            log.warn("[DB MIGRATION] No se pudo añadir combos.pregunta_nueva_id (se reintentará al reiniciar): {}",
                    e.getMessage());
            return;
        }
        try {
            // Extraer solo dígitos tras PADRE: (evita CAST de textos tipo "Reciclado hacia JORNADA 4").
            final String joinHijos =
                    "INNER JOIN ( "
                            + "  SELECT h.combo_id AS hijo_id, "
                            + "         CAST(REGEXP_SUBSTR(SUBSTRING_INDEX(h.notas, 'PADRE:', -1), '^[0-9]+') AS UNSIGNED) AS padre_id "
                            + "  FROM historial_jornadas h "
                            + "  WHERE h.notas REGEXP 'RECICLAJE_PARCIAL_COMBO_HIJO;PADRE:[0-9]+' "
                            + ") r ON r.hijo_id = c.id ";

            // Solo marcar si hay exactamente 1 pregunta del hijo ausente en el padre.
            int updated = jdbcTemplate.update(
                    "UPDATE combos c "
                            + joinHijos
                            + "SET c.pregunta_nueva_id = ( "
                            + "  SELECT cp.pregunta_id FROM combos_preguntas cp "
                            + "  WHERE cp.combo_id = c.id "
                            + "    AND NOT EXISTS ( "
                            + "      SELECT 1 FROM combos_preguntas cp2 "
                            + "      WHERE cp2.combo_id = r.padre_id AND cp2.pregunta_id = cp.pregunta_id "
                            + "    ) "
                            + "  ORDER BY cp.pregunta_id LIMIT 1 "
                            + ") "
                            + "WHERE r.padre_id IS NOT NULL AND r.padre_id > 0 "
                            + "  AND ( "
                            + "    SELECT COUNT(*) FROM combos_preguntas cp "
                            + "    WHERE cp.combo_id = c.id "
                            + "      AND NOT EXISTS ( "
                            + "        SELECT 1 FROM combos_preguntas cp2 "
                            + "        WHERE cp2.combo_id = r.padre_id AND cp2.pregunta_id = cp.pregunta_id "
                            + "      ) "
                            + "  ) = 1");
            if (updated > 0) {
                log.info("[DB MIGRATION] Rellenada pregunta_nueva_id en {} combo(s) hijo con exactamente 1 nueva.", updated);
            }
            // Si hay más de 1 nueva, no pintar nada.
            int limpiados = jdbcTemplate.update(
                    "UPDATE combos c "
                            + joinHijos
                            + "SET c.pregunta_nueva_id = NULL "
                            + "WHERE c.pregunta_nueva_id IS NOT NULL "
                            + "  AND r.padre_id IS NOT NULL AND r.padre_id > 0 "
                            + "  AND ( "
                            + "    SELECT COUNT(*) FROM combos_preguntas cp "
                            + "    WHERE cp.combo_id = c.id "
                            + "      AND NOT EXISTS ( "
                            + "        SELECT 1 FROM combos_preguntas cp2 "
                            + "        WHERE cp2.combo_id = r.padre_id AND cp2.pregunta_id = cp.pregunta_id "
                            + "      ) "
                            + "  ) <> 1");
            if (limpiados > 0) {
                log.info("[DB MIGRATION] Limpiada pregunta_nueva_id en {} combo(s) con 0 o >1 nuevas.", limpiados);
            }
        } catch (Exception e) {
            log.warn("[DB MIGRATION] No se pudo rellenar combos.pregunta_nueva_id: {}", e.getMessage());
        }
    }
}


