-- Configuración para mantener datos entre ejecuciones
-- Solo crear tablas si no existen

-- Configurar las variables de sesión para UTF-8
SET NAMES utf8mb4;
SET CHARACTER SET utf8mb4;
SET character_set_client = utf8mb4;
SET character_set_results = utf8mb4;
SET character_set_connection = utf8mb4;
SET collation_connection = utf8mb4_unicode_ci;

-- Las tablas se crean solo si no existen para mantener los datos entre ejecuciones
-- Los datos se preservan entre reinicios de la aplicación

-- Crear tabla de usuarios
CREATE TABLE IF NOT EXISTS usuarios (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(50) NOT NULL,
    password VARCHAR(255) NOT NULL,
    rol ENUM('ROLE_ADMIN', 'ROLE_CONSULTA', 'ROLE_GUION', 'ROLE_VERIFICACION', 'ROLE_DIRECCION') NOT NULL,
    version BIGINT DEFAULT 0
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Catálogo de temáticas para preguntas
CREATE TABLE IF NOT EXISTS tematicas_preguntas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL UNIQUE,
    fecha_creacion datetime(6),
    creacion_usuario_id BIGINT,
    version BIGINT DEFAULT 0,
    FOREIGN KEY (creacion_usuario_id) REFERENCES usuarios(id)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Catálogo de temáticas de cuestionarios y de combos
CREATE TABLE IF NOT EXISTS tematicas_combos (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL UNIQUE,
    fecha_creacion datetime(6),
    creacion_usuario_id BIGINT,
    version BIGINT DEFAULT 0,
    FOREIGN KEY (creacion_usuario_id) REFERENCES usuarios(id)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Catálogo de subtemas para preguntas
CREATE TABLE IF NOT EXISTS subtemas_preguntas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL UNIQUE,
    fecha_creacion datetime(6),
    creacion_usuario_id BIGINT,
    version BIGINT DEFAULT 0,
    FOREIGN KEY (creacion_usuario_id) REFERENCES usuarios(id)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Crear tabla de preguntas
CREATE TABLE IF NOT EXISTS preguntas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    creacion_usuario_id BIGINT,
    fecha_creacion datetime(6),
    fecha_verificacion datetime(6),
    verificacion_usuario_id BIGINT,
    respuesta VARCHAR(500) NOT NULL,
    tematica VARCHAR(100) NOT NULL,
    pregunta TEXT NOT NULL,
    subtema VARCHAR(100),
    datos_extra TEXT,
    fuentes TEXT,
    autor VARCHAR(100),
    notas TEXT,
    notas_verificacion TEXT,
    notas_direccion TEXT,
    verificacion TEXT,
    estado ENUM('borrador', 'para_verificar', 'verificada', 'revisar', 'corregir', 'rechazada', 'aprobada', 'para_aprobar', 'usada') NOT NULL,
    estado_disponibilidad ENUM('disponible', 'usada', 'liberada', 'descartada'),
    factor ENUM('X', 'X2', 'X3'),
    nivel ENUM('_0', '_1LS', '_2NLS', '_3LS', '_4NLS', '_5LS', '_5NLS') NOT NULL,
    version BIGINT DEFAULT 0
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Crear tabla de cuestionarios
CREATE TABLE IF NOT EXISTS cuestionarios (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    creacion_usuario_id BIGINT NOT NULL,
    fecha_creacion datetime(6),
    estado ENUM('borrador', 'revisar', 'corregir', 'aprobado', 'adjudicado', 'grabado') NOT NULL,
    nivel ENUM('_1LS', '_2NLS', '_3LS', '_4NLS', 'PM1', 'PM2', 'PM3', 'NORMAL') NOT NULL,
    tematica VARCHAR(100),
    notas_direccion TEXT,
    version BIGINT DEFAULT 0
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Crear tabla de combos
CREATE TABLE IF NOT EXISTS combos (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    creacion_usuario_id BIGINT NOT NULL,
    fecha_creacion datetime(6),
    estado ENUM('borrador', 'revisar', 'corregir', 'aprobado', 'adjudicado', 'grabado') NOT NULL,
    nivel ENUM('_5LS', '_5NLS', 'NORMAL') NOT NULL,
    tipo ENUM('P', 'A', 'D', 'R'),
    tematica VARCHAR(100),
    notas_direccion TEXT,
    pregunta_usada_id BIGINT NULL,
    version BIGINT DEFAULT 0
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Crear tabla de relación cuestionarios-preguntas
CREATE TABLE IF NOT EXISTS cuestionarios_preguntas (
    cuestionario_id BIGINT NOT NULL,
    pregunta_id BIGINT NOT NULL,
    factor_multiplicacion INTEGER,
    PRIMARY KEY (cuestionario_id, pregunta_id)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Crear tabla de relación combos-preguntas
CREATE TABLE IF NOT EXISTS combos_preguntas (
    combo_id BIGINT NOT NULL,
    pregunta_id BIGINT NOT NULL,
    factor_multiplicacion VARCHAR(10),
    posicion INT,
    PRIMARY KEY (combo_id, pregunta_id)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Crear tabla de configuración global
CREATE TABLE IF NOT EXISTS configuracion_global (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    clave VARCHAR(255) NOT NULL UNIQUE,
    descripcion VARCHAR(255),
    valor VARCHAR(255) NOT NULL,
    version BIGINT DEFAULT 0
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Crear tabla de programas
CREATE TABLE IF NOT EXISTS programas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    codigo VARCHAR(32) UNIQUE,
    temporada INTEGER NOT NULL,
    fecha_emision DATE,
    duracion_acumulada TIME(6),
    duracion_objetivo VARCHAR(255) DEFAULT '45m',
    resultado_acumulado DECIMAL(10,2),
    dato_audiencia_share DECIMAL(5,2),
    dato_audiencia_target DECIMAL(5,2),
    estado ENUM('borrador', 'grabado', 'editado', 'programado', 'emitido') NOT NULL,
    total_premios DECIMAL(10,2),
    gap VARCHAR(255),
    total_concursantes INTEGER,
    creditos_especiales TEXT,
    notas TEXT,
    version BIGINT DEFAULT 0
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Crear tabla de jornadas
CREATE TABLE IF NOT EXISTS jornadas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(255) NOT NULL,
    fecha_jornada DATE,
    lugar VARCHAR(255),
    estado ENUM('preparacion', 'lista', 'en_grabacion', 'completada', 'archivada') NOT NULL DEFAULT 'preparacion',
    creacion_usuario_id BIGINT NOT NULL,
    fecha_creacion datetime(6),
    notas TEXT,
    version BIGINT DEFAULT 0
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Crear tabla de relación jornadas-cuestionarios (slot 1-6: hueco fijo, no se compacta)
CREATE TABLE IF NOT EXISTS jornadas_cuestionarios (
    jornada_id BIGINT NOT NULL,
    cuestionario_id BIGINT NOT NULL,
    slot INT NOT NULL,
    PRIMARY KEY (jornada_id, cuestionario_id),
    UNIQUE KEY uk_jornada_cuestionario_slot (jornada_id, slot)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Crear tabla de relación jornadas-combos (slot 1-6: hueco fijo, no se compacta)
CREATE TABLE IF NOT EXISTS jornadas_combos (
    jornada_id BIGINT NOT NULL,
    combo_id BIGINT NOT NULL,
    slot INT NOT NULL,
    PRIMARY KEY (jornada_id, combo_id),
    UNIQUE KEY uk_jornada_combo_slot (jornada_id, slot)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Crear tabla de concursantes
CREATE TABLE IF NOT EXISTS concursantes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    numero_concursante INTEGER,
    jornada_id BIGINT,
    dia_grabacion DATE,
    lugar VARCHAR(255),
    nombre VARCHAR(255),
    edad VARCHAR(20),
    ocupacion VARCHAR(255),
    redes_sociales VARCHAR(255),
    cuestionario_id BIGINT,
    combo_id BIGINT,
    xusoker ENUM('NO USÓ', 'CONTINÚE', 'AL VERRÉS', 'RECICLA', 'LLAMADA'),
    factor_x VARCHAR(255),
    resultado INTEGER,
    notas_grabacion TEXT,
    guionista VARCHAR(255),
    valoracion_guionista TEXT,
    estado VARCHAR(255),
    momentos_destacados TEXT,
    duracion VARCHAR(255),
    duracion_direccion VARCHAR(255),
    duracion_final VARCHAR(255),
    valoracion_final TEXT,
    numero_programa INTEGER,
    orden_escaleta INTEGER,
    bonico VARCHAR(255),
    premio DECIMAL(10,2),
    foto VARCHAR(255),
    creditos_especiales TEXT,
    temporada INT NULL,
    rec_p1 TEXT NULL,
    rec_p2 TEXT NULL,
    rec_p3 TEXT NULL,
    rec_p4 TEXT NULL,
    rec_p5 TEXT NULL,
    version BIGINT DEFAULT 0
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Un concursante puede salir en varios programas. La ficha conserva uno en numero_programa.
CREATE TABLE IF NOT EXISTS programas_concursantes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    programa_id BIGINT NOT NULL,
    concursante_id BIGINT NOT NULL,
    orden_escaleta INT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_programa_concursante (programa_id, concursante_id),
    UNIQUE KEY uk_programa_orden (programa_id, orden_escaleta)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Reposiciones (REPE, LB, VB). No ocupan numero_programa del concursante.
CREATE TABLE IF NOT EXISTS programas_repetidos (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tipo VARCHAR(16) NOT NULL,
    codigo VARCHAR(32) NOT NULL,
    temporada INT NOT NULL,
    fecha_emision DATE NULL,
    programa_original_codigo VARCHAR(32) NULL,
    fecha_original DATE NULL,
    estado ENUM('borrador', 'grabado', 'editado', 'programado', 'emitido') NOT NULL,
    total_premios DECIMAL(10,2) NULL,
    gap VARCHAR(255) NULL,
    total_concursantes INT NULL,
    creditos_especiales TEXT NULL,
    notas TEXT NULL,
    version BIGINT DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_repetido (tipo, codigo, temporada, fecha_emision)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS programas_repetidos_concursantes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    programa_repetido_id BIGINT NOT NULL,
    concursante_id BIGINT NOT NULL,
    orden_escaleta INT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_repe_conc (programa_repetido_id, concursante_id),
    UNIQUE KEY uk_repe_orden (programa_repetido_id, orden_escaleta)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Las claves foráneas ya están definidas en las tablas con FOREIGN KEY
-- No es necesario añadirlas con ALTER TABLE ya que se crean automáticamente

-- Crear tabla de historial de jornadas
CREATE TABLE IF NOT EXISTS historial_jornadas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    jornada_id BIGINT NOT NULL,
    cuestionario_id BIGINT,
    combo_id BIGINT,
    tipo_asignacion ENUM('CUESTIONARIO', 'COMBO') NOT NULL,
    estado_asignacion ENUM('asignado', 'usado', 'no_usado', 'reaprovechado') NOT NULL DEFAULT 'asignado',
    fecha_asignacion datetime(6),
    fecha_uso datetime(6),
    pregunta_usada_id BIGINT,
    notas TEXT,
    version BIGINT DEFAULT 0,
    FOREIGN KEY (jornada_id) REFERENCES jornadas (id),
    FOREIGN KEY (cuestionario_id) REFERENCES cuestionarios (id),
    FOREIGN KEY (combo_id) REFERENCES combos (id),
    FOREIGN KEY (pregunta_usada_id) REFERENCES preguntas (id)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Bloqueos exclusivos de edición (modal / sincronización entre usuarios)
CREATE TABLE IF NOT EXISTS edit_locks (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    entity_type VARCHAR(40) NOT NULL,
    entity_id BIGINT NOT NULL,
    usuario_id BIGINT NOT NULL,
    usuario_nombre VARCHAR(100) NOT NULL,
    expires_at datetime(6) NOT NULL,
    created_at datetime(6) NOT NULL,
    updated_at datetime(6) NOT NULL,
    UNIQUE KEY uk_edit_locks_entity (entity_type, entity_id)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Operaciones deshacibles (Ctrl+Z respaldado por backend)
-- Guarda, por usuario, las acciones inversas necesarias para revertir una operación.
-- Retención: máximo 50 operaciones por usuario y máximo 1 hora de antigüedad.
CREATE TABLE IF NOT EXISTS operaciones_undo (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    usuario_id BIGINT NOT NULL,
    tipo_operacion VARCHAR(64) NOT NULL,
    descripcion VARCHAR(500),
    datos_undo LONGTEXT NOT NULL,
    fecha_creacion datetime(6) NOT NULL,
    deshecha TINYINT(1) NOT NULL DEFAULT 0,
    INDEX idx_undo_usuario_fecha (usuario_id, fecha_creacion)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Registro de auditoría de operaciones críticas
CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    usuario_id BIGINT,
    usuario_nombre VARCHAR(100),
    timestamp datetime(6) NOT NULL,
    operation_type VARCHAR(50) NOT NULL,
    entity_type VARCHAR(50) NOT NULL,
    entity_id BIGINT,
    description VARCHAR(1000),
    old_values TEXT,
    new_values TEXT,
    ip_address VARCHAR(45),
    user_agent VARCHAR(500),
    result VARCHAR(50) NOT NULL,
    error_message VARCHAR(1000),
    duration_ms BIGINT,
    FOREIGN KEY (usuario_id) REFERENCES usuarios(id)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Actualizar enum de estados de combos para incluir 'reaprovechado' y 'liberado'
ALTER TABLE combos MODIFY COLUMN estado ENUM('borrador', 'revisar', 'corregir', 'aprobado', 'adjudicado', 'grabado', 'reaprovechado', 'liberado') NOT NULL;

-- Pregunta usada al reciclar un combo parcialmente (tablas ya existentes).
-- MySQL 8.0 no soporta ADD COLUMN IF NOT EXISTS (sí MariaDB).
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'combos' AND COLUMN_NAME = 'pregunta_usada_id'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE combos ADD COLUMN pregunta_usada_id BIGINT NULL',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Cuestionarios y combos comparten tematicas_combos.
-- Si queda la tabla antigua tematicas, se copian sus filas y se elimina.
-- MySQL 5.7: no falla si la tabla vieja ya no existe.
SET @existe_tematicas := (
    SELECT COUNT(*) FROM information_schema.tables
    WHERE table_schema = DATABASE() AND table_name = 'tematicas'
);
SET @sql_copia_tematicas := IF(@existe_tematicas > 0,
    'INSERT IGNORE INTO tematicas_combos (nombre, fecha_creacion, creacion_usuario_id, version) SELECT nombre, fecha_creacion, creacion_usuario_id, IFNULL(version, 0) FROM tematicas',
    'SELECT 1');
PREPARE stmt_copia_tematicas FROM @sql_copia_tematicas;
EXECUTE stmt_copia_tematicas;
DEALLOCATE PREPARE stmt_copia_tematicas;
SET @sql_drop_tematicas := IF(@existe_tematicas > 0, 'DROP TABLE tematicas', 'SELECT 1');
PREPARE stmt_drop_tematicas FROM @sql_drop_tematicas;
EXECUTE stmt_drop_tematicas;
DEALLOCATE PREPARE stmt_drop_tematicas; 