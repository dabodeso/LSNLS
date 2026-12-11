package com.lsnls.service;

import com.lsnls.entity.Combo;
import com.lsnls.entity.Combo.EstadoCombo;
import com.lsnls.entity.Combo.NivelCombo;
import com.lsnls.entity.Pregunta;
import com.lsnls.entity.PreguntaCombo;
import com.lsnls.entity.Usuario;
import com.lsnls.repository.ComboRepository;
import com.lsnls.repository.PreguntaRepository;
import com.lsnls.repository.PreguntaComboRepository;
import com.lsnls.repository.TematicaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.HashSet;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Collections;
import javax.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import com.lsnls.dto.CrearComboDTO;

@Service
@Transactional
@lombok.extern.slf4j.Slf4j
public class ComboService {
    
    @Autowired
    private ComboRepository comboRepository;
    
    @Autowired
    private PreguntaRepository preguntaRepository;

    @Autowired
    private PreguntaComboRepository preguntaComboRepository;
    
    @Autowired
    private TematicaRepository tematicaRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private UndoService undoService;

    @Autowired
    private AuthorizationService authorizationService;

    @Autowired
    private PreguntaService preguntaService;

    public Combo crear(Combo combo) {
        combo.setFechaCreacion(LocalDateTime.now());
        combo.setEstado(EstadoCombo.borrador);
        return comboRepository.save(combo);
    }

    public List<Combo> obtenerTodos() {
        return comboRepository.findAll();
    }
    
    public Map<String, Object> obtenerTodosPaginados(int page, int size) {
        // Crear objeto Pageable para paginación
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        
        // Obtener el total de combos
        long totalCombos = comboRepository.count();
        
        // Obtener combos paginados
        List<Combo> combosPaginados = comboRepository.findAllPaginados(pageable);
        
        List<Map<String, Object>> dtos = mapearCombosListado(combosPaginados);
        
        // Construir respuesta
        Map<String, Object> response = new java.util.HashMap<>();
        response.put("combos", dtos);
        response.put("currentPage", page);
        response.put("totalItems", totalCombos);
        response.put("totalPages", Math.ceil((double) totalCombos / size));
        
        return response;
    }

    public Optional<Combo> obtenerPorId(Long id) {
        return comboRepository.findById(id);
    }

    public Optional<Combo> obtenerConPreguntas(Long id) {
        try {
            @SuppressWarnings("unchecked")
            List<Combo> resultados = entityManager.createQuery(
                "SELECT DISTINCT c FROM Combo c " +
                "LEFT JOIN FETCH c.preguntas pc " +
                "LEFT JOIN FETCH pc.pregunta p " +
                "LEFT JOIN FETCH p.creacionUsuario " +
                "WHERE c.id = :comboId"
            ).setParameter("comboId", id).getResultList();
            
            if (resultados.isEmpty()) {
                return Optional.empty();
            }
            
            return Optional.of(resultados.get(0));
            
        } catch (Exception e) {
            log.error("Error al obtener combo {} con preguntas: {}", id, e.getMessage(), e);
            return Optional.empty();
        }
    }

    public List<Combo> obtenerPorEstado(EstadoCombo estado) {
        return comboRepository.findByEstado(estado);
    }

    public List<Combo> obtenerPorNivel(NivelCombo nivel) {
        return comboRepository.findByNivel(nivel);
    }
    
    
    public Map<String, Object> filtrarCombos(String estado, String tipo, String tematica, String subtema, String texto, int page, int size) {
        // Crear objeto Pageable para paginación
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));

        Page<Combo> paginaCombos;

        // Si hay texto, buscar en preguntas y respuestas usando consulta nativa
        if (texto != null && !texto.trim().isEmpty()) {
            String textoBusqueda = "%" + texto.trim().toLowerCase() + "%";
            
            // Construir consulta nativa para buscar combos que tengan preguntas o respuestas con el texto
            String sql = "SELECT DISTINCT c.id FROM combos c " +
                        "INNER JOIN combos_preguntas cp ON c.id = cp.combo_id " +
                        "INNER JOIN preguntas p ON cp.pregunta_id = p.id " +
                        "WHERE (LOWER(p.pregunta) LIKE :texto OR LOWER(p.respuesta) LIKE :texto)";
            
            if (estado != null && !estado.isEmpty()) {
                sql += " AND c.estado = :estado";
            }
            if (tipo != null && !tipo.isEmpty()) {
                sql += " AND c.tipo = :tipo";
            }
            if (tematica != null && !tematica.isEmpty()) {
                sql += " AND LOWER(c.tematica) LIKE :tematica";
            }
            if (subtema != null && !subtema.isEmpty()) {
                sql += " AND LOWER(p.subtema) LIKE :subtema";
            }
            
            sql += " ORDER BY c.id DESC";
            
            // Ejecutar consulta nativa
            javax.persistence.Query query = entityManager.createNativeQuery(sql);
            query.setParameter("texto", textoBusqueda);
            if (estado != null && !estado.isEmpty()) {
                query.setParameter("estado", estado);
            }
            if (tipo != null && !tipo.isEmpty()) {
                query.setParameter("tipo", tipo);
            }
            if (tematica != null && !tematica.isEmpty()) {
                query.setParameter("tematica", "%" + tematica.toLowerCase() + "%");
            }
            if (subtema != null && !subtema.isEmpty()) {
                query.setParameter("subtema", "%" + subtema.toLowerCase() + "%");
            }
            query.setFirstResult((int) pageable.getOffset());
            query.setMaxResults(pageable.getPageSize());
            
            @SuppressWarnings("unchecked")
            List<Number> resultadoIds = query.getResultList();
            
            // Obtener el total de resultados
            String countSql = "SELECT COUNT(DISTINCT c.id) FROM combos c " +
                             "INNER JOIN combos_preguntas cp ON c.id = cp.combo_id " +
                             "INNER JOIN preguntas p ON cp.pregunta_id = p.id " +
                             "WHERE (LOWER(p.pregunta) LIKE :texto OR LOWER(p.respuesta) LIKE :texto)";
            if (estado != null && !estado.isEmpty()) {
                countSql += " AND c.estado = :estado";
            }
            if (tipo != null && !tipo.isEmpty()) {
                countSql += " AND c.tipo = :tipo";
            }
            if (tematica != null && !tematica.isEmpty()) {
                countSql += " AND LOWER(c.tematica) LIKE :tematica";
            }
            if (subtema != null && !subtema.isEmpty()) {
                countSql += " AND LOWER(p.subtema) LIKE :subtema";
            }
            
            javax.persistence.Query countQuery = entityManager.createNativeQuery(countSql);
            countQuery.setParameter("texto", textoBusqueda);
            if (estado != null && !estado.isEmpty()) {
                countQuery.setParameter("estado", estado);
            }
            if (tipo != null && !tipo.isEmpty()) {
                countQuery.setParameter("tipo", tipo);
            }
            if (tematica != null && !tematica.isEmpty()) {
                countQuery.setParameter("tematica", "%" + tematica.toLowerCase() + "%");
            }
            if (subtema != null && !subtema.isEmpty()) {
                countQuery.setParameter("subtema", "%" + subtema.toLowerCase() + "%");
            }
            
            long total = ((Number) countQuery.getSingleResult()).longValue();
            
            List<Long> ids = new ArrayList<>();
            for (Number id : resultadoIds) {
                if (id != null) ids.add(id.longValue());
            }
            List<Map<String, Object>> dtos = mapearCombosPorIds(ids);
            
            // Construir respuesta
            Map<String, Object> response = new HashMap<>();
            response.put("combos", dtos);
            response.put("currentPage", page);
            response.put("totalItems", total);
            response.put("totalPages", (int) Math.ceil((double) total / size));
            
            return response;
        }

        // Aplicar filtros y paginaci?n directamente en la consulta a la base de datos
        if (estado != null && !estado.isEmpty() && tipo != null && !tipo.isEmpty() && tematica != null && !tematica.isEmpty()) {
            // Filtrar por estado, tipo y tem?tica
            EstadoCombo estadoEnum = EstadoCombo.valueOf(estado);
            Combo.TipoCombo tipoEnum = Combo.TipoCombo.valueOf(tipo);
            paginaCombos = comboRepository.findByEstadoAndTipoAndTematica(estadoEnum, tipoEnum, tematica, pageable);
        } else if (estado != null && !estado.isEmpty() && tipo != null && !tipo.isEmpty()) {
            // Filtrar por estado y tipo
            EstadoCombo estadoEnum = EstadoCombo.valueOf(estado);
            Combo.TipoCombo tipoEnum = Combo.TipoCombo.valueOf(tipo);
            paginaCombos = comboRepository.findByEstadoAndTipo(estadoEnum, tipoEnum, pageable);
        } else if (estado != null && !estado.isEmpty() && tematica != null && !tematica.isEmpty()) {
            // Filtrar por estado y tem?tica
            EstadoCombo estadoEnum = EstadoCombo.valueOf(estado);
            paginaCombos = comboRepository.findByEstadoAndTematica(estadoEnum, tematica, pageable);
        } else if (tipo != null && !tipo.isEmpty() && tematica != null && !tematica.isEmpty()) {
            // Filtrar por tipo y tem?tica
            Combo.TipoCombo tipoEnum = Combo.TipoCombo.valueOf(tipo);
            paginaCombos = comboRepository.findByTipoAndTematica(tipoEnum, tematica, pageable);
        } else if (estado != null && !estado.isEmpty()) {
            // Filtrar solo por estado
            EstadoCombo estadoEnum = EstadoCombo.valueOf(estado);
            paginaCombos = comboRepository.findByEstado(estadoEnum, pageable);
        } else if (tipo != null && !tipo.isEmpty()) {
            // Filtrar solo por tipo
            Combo.TipoCombo tipoEnum = Combo.TipoCombo.valueOf(tipo);
            paginaCombos = comboRepository.findByTipo(tipoEnum, pageable);
        } else if (tematica != null && !tematica.isEmpty()) {
            // Filtrar solo por tem?tica
            paginaCombos = comboRepository.findByTematica(tematica, pageable);
        } else {
            // Si no hay filtros, usar la paginaci?n existente
            return obtenerTodosPaginados(page, size);
        }

        List<Map<String, Object>> dtos = mapearCombosListado(paginaCombos.getContent());

        // Construir respuesta
        Map<String, Object> response = new HashMap<>();
        response.put("combos", dtos);
        response.put("currentPage", paginaCombos.getNumber());
        response.put("totalItems", paginaCombos.getTotalElements());
        response.put("totalPages", paginaCombos.getTotalPages());

        log.debug("Filtrado de combos con paginaci?n optimizada - P?gina: " + page + ", Tama?o: " + size +
                          ", Total: " + paginaCombos.getTotalElements() +
                          ", Combos en esta p?gina: " + dtos.size());

        return response;
    }
    
    public Map<String, Object> filtrarCombosPorId(String idStr, int page, int size) {
        // Crear objeto Pageable para paginaci?n
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        
        try {
            // Intentar buscar por ID exacto
            Long id = Long.parseLong(idStr);
            Optional<Combo> combo = comboRepository.findById(id);
            if (combo.isPresent()) {
                // Si se encuentra el combo exacto, devolverlo
                Map<String, Object> dto = obtenerComboConSlots(combo.get().getId());
                if (dto != null) {
                    Map<String, Object> response = new HashMap<>();
                    response.put("combos", List.of(dto));
                    response.put("currentPage", 0);
                    response.put("totalItems", 1);
                    response.put("totalPages", 1);
                    return response;
                }
            }
        } catch (NumberFormatException e) {
            // Si no es un n?mero, buscar por coincidencia parcial
        }
        
        // Buscar por coincidencia parcial en el ID
        Page<Combo> paginaCombos = comboRepository.findByIdContaining(idStr, pageable);
        
        List<Map<String, Object>> dtos = mapearCombosListado(paginaCombos.getContent());

        // Construir respuesta
        Map<String, Object> response = new HashMap<>();
        response.put("combos", dtos);
        response.put("currentPage", paginaCombos.getNumber());
        response.put("totalItems", paginaCombos.getTotalElements());
        response.put("totalPages", paginaCombos.getTotalPages());

        return response;
    }

    /**
     * Obtiene combos disponibles para asignar: solo 'aprobado'.
     */
    public List<Combo> obtenerDisponiblesParaConcursantes() {
        // Obtener combos aprobados, adjudicados o grabados (disponibles para asignar)
        List<Combo> aprobados = comboRepository.findByEstado(EstadoCombo.aprobado);
        List<Combo> adjudicados = comboRepository.findByEstado(EstadoCombo.adjudicado);
        List<Combo> grabados = comboRepository.findByEstado(EstadoCombo.grabado);
        
        // Combinar todas las listas - permitir cualquiera de estos estados
        List<Combo> disponibles = new ArrayList<>();
        disponibles.addAll(aprobados);
        disponibles.addAll(adjudicados);
        disponibles.addAll(grabados);
        
        // Ordenar por ID descendente (más recientes primero)
        disponibles.sort((a, b) -> b.getId().compareTo(a.getId()));
        return disponibles;
    }

    public List<Combo> obtenerPorUsuario(Usuario usuario) {
        return comboRepository.findByCreacionUsuario(usuario);
    }

    public Combo actualizar(Long id, Combo combo) {
        if (comboRepository.existsById(id)) {
            combo.setId(id);
            return comboRepository.save(combo);
        }
        return null;
    }

    public void validarCompletoParaAprobar(Combo combo) {
        if (combo == null) {
            throw new IllegalArgumentException("Combo no encontrado");
        }
        Set<PreguntaCombo> preguntas = combo.getPreguntas();
        int total = preguntas == null ? 0 : preguntas.size();
        if (total != 3) {
            throw new IllegalArgumentException(
                "Un combo debe tener exactamente 3 preguntas multiplicadoras (PM1, PM2, PM3) para un estado distinto de borrador. Actual: " + total);
        }
        boolean factorX2 = false;
        boolean factorX3 = false;
        boolean factorX = false;
        Set<Integer> posiciones = new HashSet<>();
        for (PreguntaCombo pc : preguntas) {
            if (pc.getPregunta() == null || pc.getPregunta().getNivel() == null) {
                throw new IllegalArgumentException("El combo tiene preguntas incompletas");
            }
            if (pc.getPosicion() != null) {
                posiciones.add(pc.getPosicion());
            }
            String factor = pc.getFactorMultiplicacion();
            if (factor == null) {
                throw new IllegalArgumentException("Todas las preguntas del combo deben tener factor (X2, X3, X)");
            }
            if ("X2".equals(factor) || "2".equals(factor)) {
                factorX2 = true;
            } else if ("X3".equals(factor) || "3".equals(factor)) {
                factorX3 = true;
            } else if ("X".equals(factor) || "0".equals(factor) || "1".equals(factor)) {
                factorX = true;
            }
        }
        if (posiciones.size() == 3 && posiciones.contains(1) && posiciones.contains(2) && posiciones.contains(3)) {
            return;
        }
        if (!factorX2 || !factorX3 || !factorX) {
            throw new IllegalArgumentException(
                "El combo debe tener las tres preguntas multiplicadoras (PM1/X2, PM2/X3, PM3/X) para un estado distinto de borrador");
        }
    }

    public void validarTransicionEstado(EstadoCombo estadoActual, EstadoCombo nuevoEstado, boolean usuarioEsAdmin) {
        com.lsnls.config.TransicionesEstado.validar(estadoActual, nuevoEstado, usuarioEsAdmin);
    }

    public Combo cambiarEstado(Long id, EstadoCombo nuevoEstado) {
        return cambiarEstado(id, nuevoEstado, false);
    }

    public Combo cambiarEstado(Long id, EstadoCombo nuevoEstado, boolean usuarioEsAdmin) {
        Optional<Combo> conPreguntas = obtenerConPreguntas(id);
        if (conPreguntas.isEmpty()) {
            return null;
        }
        Combo combo = conPreguntas.get();
        validarTransicionEstado(combo.getEstado(), nuevoEstado, usuarioEsAdmin);
        // Admin: solo exigir completo al pasar a aprobado.
        // Resto de roles: exigir completo para cualquier estado distinto de borrador.
        boolean exigeCompleto = nuevoEstado == EstadoCombo.aprobado
            || (nuevoEstado != EstadoCombo.borrador && !usuarioEsAdmin);
        if (exigeCompleto) {
            validarCompletoParaAprobar(combo);
        }
        combo.setEstado(nuevoEstado);
        return comboRepository.save(combo);
    }

    public boolean estaAsignadoAJornada(Long comboId) {
        Long count = entityManager.createQuery(
            "SELECT COUNT(a) FROM JornadaComboAsignacion a WHERE a.combo.id = :id", Long.class)
            .setParameter("id", comboId)
            .getSingleResult();
        return count != null && count > 0;
    }

    public boolean agregarPregunta(Long comboId, Long preguntaId, Integer factorMultiplicacion, Integer posicion) {
        Optional<Combo> comboOpt = comboRepository.findById(comboId);
        Optional<Pregunta> preguntaOpt = preguntaRepository.findById(preguntaId);

        if (comboOpt.isEmpty() || preguntaOpt.isEmpty()) {
            return false;
        }
        Combo combo = comboOpt.get();
        Pregunta pregunta = preguntaOpt.get();
        // Fuera del persistence context antes de tocarlas. Si siguen managed,
        // el flush del commit (o el auto-flush de un nativo) hace un segundo UPDATE
        // de preguntas después del INSERT: la FK de combos_preguntas, la nueva y la
        // del padre, ya tiene un lock compartido sobre preguntas.id y ese UPDATE
        // espera el exclusivo hasta el timeout.
        entityManager.detach(combo);
        entityManager.detach(pregunta);
        preguntaService.sincronizarEstadoDesdeBase(pregunta);

        boolean sobranteReciclaje = preguntaService.esSobranteDeReciclaje(preguntaId);
        // Al reenganchar en el padre reciclado se conserva liberada. Al asignar a un
        // combo nuevo un sobrante pasa a usada (consumo real en el destino).
        boolean conservarLiberada = (combo.getPreguntaUsadaId() != null
                && !combo.getPreguntaUsadaId().equals(preguntaId))
            || preguntaService.comboRecicladoConservaPregunta(comboId, preguntaId);

        // Aprobada o verificada. Un sobrante o una liberada se aceptan aunque el enum
        // en memoria siguiera en usada. No se muta la entidad: un setter la dejaría sucia
        // y Hibernate emitiría un segundo UPDATE de la misma fila.
        Pregunta.EstadoPregunta estadoActual = pregunta.getEstado();
        boolean liberada = pregunta.getEstadoDisponibilidad() != null
                && pregunta.getEstadoDisponibilidad().esLiberada();
        boolean reutilizable = sobranteReciclaje || liberada;
        boolean estadoOk = estadoActual != null && estadoActual.permiteAsignacionAGrupo();
        if (!estadoOk && !reutilizable) {
            String estadoTxt = estadoActual != null ? estadoActual.name() : "null";
            throw new RuntimeException(
                "La pregunta debe estar aprobada o verificada para ser agregada a un combo (estado actual: "
                    + estadoTxt + ")");
        }
        if (!estadoOk && reutilizable) {
            log.info("[AGREGAR PREGUNTA] Pregunta {} reutilizable (sobranteReciclaje={}, liberada={}): "
                    + "estado en memoria {} se trata como aprobada",
                preguntaId, sobranteReciclaje, liberada,
                estadoActual != null ? estadoActual.name() : "null");
        }

        // disponible: no reutilizar si sigue en un junction.
        // liberada o sobrante de reciclaje: el enlace al padre puede quedarse.
        if (!reutilizable) {
            if (pregunta.getEstadoDisponibilidad() != null
                    && !pregunta.getEstadoDisponibilidad().permiteReasignacion()) {
                throw new RuntimeException(mensajePreguntaNoAsignable(pregunta));
            }
            if (preguntaService.bloqueaReasignacionPorEnlace(preguntaId, pregunta.getEstadoDisponibilidad())) {
                throw new RuntimeException(
                    "La pregunta " + preguntaId + " ya está asignada a otro cuestionario o combo y no se puede volver a usar");
            }
        }

        PreguntaCombo.PreguntaComboId checkId = new PreguntaCombo.PreguntaComboId();
        checkId.setPreguntaId(preguntaId);
        checkId.setComboId(comboId);
        if (preguntaComboRepository.existsById(checkId)) {
            throw new RuntimeException("La pregunta ya est? agregada a este combo");
        }

        // Una sola escritura de la fila, y siempre ANTES del INSERT.
        // Asignar al combo nuevo la marca usada. El padre reciclado, si esta
        // pregunta no es la consumida, la deja aprobada y liberada.
        // El timeout corto vale solo para estas dos sentencias: si otra transacción
        // tiene la fila, se falla enseguida en vez de encadenar 50s de espera.
        boolean hijoReciclaje = esComboHijoReciclajeParcial(comboId);
        try (EsperaLock.Ventana espera = EsperaLock.abrir(entityManager)) {
            String sqlEstado = conservarLiberada
                ? "UPDATE preguntas SET estado = 'aprobada', estado_disponibilidad = 'liberada' WHERE id = ?"
                : "UPDATE preguntas SET estado = 'usada', estado_disponibilidad = 'usada' WHERE id = ?";
            entityManager.createNativeQuery(sqlEstado)
                .setParameter(1, preguntaId)
                .executeUpdate();
            insertarPreguntaCombo(comboId, preguntaId, factorMultiplicacion, posicion);
            if (hijoReciclaje) {
                // Solo se pinta si queda exactamente 1 pregunta nueva vs el padre.
                persistirPreguntaNuevaId(comboId, resolverUnicaPreguntaNuevaPostReciclaje(comboId));
            }
            return true;
        }
    }

    /**
     * Combo creado como hijo de un reciclaje parcial (historial
     * {@code RECICLAJE_PARCIAL_COMBO_HIJO}). Las preguntas que se añaden después
     * son "nuevas" respecto a las 2 sobrantes.
     */
    boolean esComboHijoReciclajeParcial(Long comboId) {
        if (comboId == null) {
            return false;
        }
        try {
            Object raw = entityManager.createNativeQuery(
                    "SELECT COUNT(*) FROM historial_jornadas "
                        + "WHERE combo_id = ? AND notas LIKE 'RECICLAJE_PARCIAL_COMBO_HIJO%'")
                .setParameter(1, comboId)
                .getSingleResult();
            return aLong(raw) > 0L;
        } catch (Exception e) {
            log.warn("No se pudo comprobar si el combo {} es hijo de reciclaje: {}", comboId, e.getMessage());
            return false;
        }
    }

    /**
     * Pregunta del hijo que no está en el padre. Solo si hay exactamente una;
     * si hay 0 o más de 1, no se marca ninguna.
     */
    Long resolverUnicaPreguntaNuevaPostReciclaje(Long comboHijoId) {
        if (comboHijoId == null) {
            return null;
        }
        Long padreId = obtenerComboPadreReciclaje(comboHijoId);
        if (padreId == null) {
            return null;
        }
        try {
            @SuppressWarnings("unchecked")
            List<Object> ids = entityManager.createNativeQuery(
                    "SELECT cp.pregunta_id FROM combos_preguntas cp "
                        + "WHERE cp.combo_id = ? "
                        + "AND NOT EXISTS ("
                        + "  SELECT 1 FROM combos_preguntas cp2 "
                        + "  WHERE cp2.combo_id = ? AND cp2.pregunta_id = cp.pregunta_id"
                        + ") "
                        + "ORDER BY cp.pregunta_id")
                .setParameter(1, comboHijoId)
                .setParameter(2, padreId)
                .getResultList();
            if (ids == null || ids.size() != 1) {
                return null;
            }
            long id = aLong(ids.get(0));
            return id > 0L ? id : null;
        } catch (Exception e) {
            log.warn("No se pudo resolver pregunta nueva del combo {}: {}", comboHijoId, e.getMessage());
            return null;
        }
    }

    Long obtenerComboPadreReciclaje(Long comboHijoId) {
        if (comboHijoId == null) {
            return null;
        }
        try {
            @SuppressWarnings("unchecked")
            List<Object> filas = entityManager.createNativeQuery(
                    "SELECT CAST(SUBSTRING_INDEX(notas, 'PADRE:', -1) AS UNSIGNED) "
                        + "FROM historial_jornadas "
                        + "WHERE combo_id = ? AND notas LIKE 'RECICLAJE_PARCIAL_COMBO_HIJO;PADRE:%' "
                        + "ORDER BY fecha_asignacion DESC")
                .setParameter(1, comboHijoId)
                .getResultList();
            if (filas == null || filas.isEmpty()) {
                return null;
            }
            long padre = aLong(filas.get(0));
            return padre > 0L ? padre : null;
        } catch (Exception e) {
            log.warn("No se pudo obtener padre de reciclaje del combo {}: {}", comboHijoId, e.getMessage());
            return null;
        }
    }

    private void persistirPreguntaNuevaId(Long comboId, Long preguntaNuevaId) {
        if (preguntaNuevaId == null) {
            entityManager.createNativeQuery(
                    "UPDATE combos SET pregunta_nueva_id = NULL WHERE id = ?")
                .setParameter(1, comboId)
                .executeUpdate();
        } else {
            entityManager.createNativeQuery(
                    "UPDATE combos SET pregunta_nueva_id = ? WHERE id = ?")
                .setParameter(1, preguntaNuevaId)
                .setParameter(2, comboId)
                .executeUpdate();
        }
    }

    private static long aLong(Object raw) {
        if (raw instanceof Number) {
            return ((Number) raw).longValue();
        }
        if (raw == null) {
            return 0L;
        }
        try {
            return Long.parseLong(raw.toString().trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /**
     * INSERT nativo: no pasa por el action queue de Hibernate, que insertaría la
     * junction (lock S de la FK) antes del UPDATE de la pregunta.
     */
    private void insertarPreguntaCombo(Long comboId, Long preguntaId, Integer factorMultiplicacion, Integer posicion) {
        String factor = factorMultiplicacion != null ? factorMultiplicacion.toString() : "1";
        try {
            if (posicion == null) {
                entityManager.createNativeQuery(
                        "INSERT INTO combos_preguntas (pregunta_id, combo_id, factor_multiplicacion) VALUES (?, ?, ?)")
                    .setParameter(1, preguntaId)
                    .setParameter(2, comboId)
                    .setParameter(3, factor)
                    .executeUpdate();
            } else {
                entityManager.createNativeQuery(
                        "INSERT INTO combos_preguntas (pregunta_id, combo_id, factor_multiplicacion, posicion) VALUES (?, ?, ?, ?)")
                    .setParameter(1, preguntaId)
                    .setParameter(2, comboId)
                    .setParameter(3, factor)
                    .setParameter(4, posicion)
                    .executeUpdate();
            }
        } catch (RuntimeException e) {
            if (mensajeContiene(e, "duplicate")) {
                throw new RuntimeException("La pregunta ya está agregada a este combo");
            }
            throw e;
        }
    }

    private static boolean mensajeContiene(Throwable error, String fragmento) {
        Throwable actual = error;
        int saltos = 0;
        while (actual != null && saltos++ < 12) {
            String mensaje = actual.getMessage();
            if (mensaje != null && mensaje.toLowerCase(Locale.ROOT).contains(fragmento)) {
                return true;
            }
            Throwable siguiente = actual.getCause();
            if (siguiente == actual) {
                break;
            }
            actual = siguiente;
        }
        return false;
    }

    public long contarPreguntasCombo(Long comboId) {
        Optional<Combo> comboOpt = comboRepository.findById(comboId);
        if (comboOpt.isEmpty()) {
            return 0;
        }
        Combo combo = comboOpt.get();
        return combo.getPreguntas() != null ? combo.getPreguntas().size() : 0;
    }

    public boolean quitarPregunta(Long comboId, Long preguntaId) {
        Optional<Combo> comboOpt = comboRepository.findById(comboId);
        Optional<Pregunta> preguntaOpt = preguntaRepository.findById(preguntaId);
        
        if (comboOpt.isPresent() && preguntaOpt.isPresent()) {
            // Eliminar la relación directamente con consulta nativa
            int relacionesEliminadas = entityManager.createNativeQuery(
                "DELETE FROM combos_preguntas WHERE combo_id = ? AND pregunta_id = ?")
                .setParameter(1, comboId)
                .setParameter(2, preguntaId)
                .executeUpdate();
            entityManager.flush();

            if (relacionesEliminadas > 0 && esComboHijoReciclajeParcial(comboId)) {
                // Tras quitar: si queda exactamente 1 nueva se marca; si hay 0 o >1, nada.
                persistirPreguntaNuevaId(comboId, resolverUnicaPreguntaNuevaPostReciclaje(comboId));
            }

            // Liberar solo si ya no queda en ningún combo/cuestionario
            preguntaService.liberarSiQuedaSinAsignacion(preguntaId);
            
            return relacionesEliminadas > 0;
        }
        return false;
    }

    @Transactional
    public boolean actualizarFactorPregunta(Long comboId, Long preguntaId, String factorMultiplicacion) {
        try {
            // Validar que el factor no est? vac?o
            if (factorMultiplicacion == null || factorMultiplicacion.trim().isEmpty()) {
                factorMultiplicacion = "X"; // Valor por defecto
            }
            
            // Verificar que el combo existe
            Optional<Combo> comboOpt = comboRepository.findById(comboId);
            if (comboOpt.isEmpty()) {
                return false;
            }
            
            // Verificar que la pregunta existe
            Optional<Pregunta> preguntaOpt = preguntaRepository.findById(preguntaId);
            if (preguntaOpt.isEmpty()) {
                return false;
            }
            
            // Crear la clave primaria compuesta para buscar la relaci?n
            PreguntaCombo.PreguntaComboId id = new PreguntaCombo.PreguntaComboId();
            id.setComboId(comboId);
            id.setPreguntaId(preguntaId);
            
            // Buscar la relaci?n
            Optional<PreguntaCombo> pcOpt = preguntaComboRepository.findById(id);
            if (pcOpt.isEmpty()) {
                return false;
            }
            
            PreguntaCombo preguntaCombo = pcOpt.get();
            
            // Actualizar el factor
            preguntaCombo.setFactorMultiplicacion(factorMultiplicacion);
            
            // Guardar la relaci?n actualizada
            preguntaComboRepository.save(preguntaCombo);
            
            // Forzar flush para asegurar que se guarde en la base de datos
            entityManager.flush();
            
            return true;
        } catch (Exception e) {
            log.warn("Error al actualizar factor: " + e.getMessage());
            return false;
        }
    }

    /**
     * Mueve una pregunta del combo una posición arriba ("up") o abajo ("down").
     * Si hay otra pregunta en la posición destino, intercambia ambas posiciones.
     * Si el slot destino está vacío, solo actualiza la posición de la pregunta.
     */
    @Transactional
    public boolean moverPosicionPregunta(Long comboId, Long preguntaId, String direccion) {
        if (direccion == null) {
            throw new IllegalArgumentException("La dirección es obligatoria (up o down)");
        }
        String dir = direccion.trim().toLowerCase();
        if (!"up".equals(dir) && !"down".equals(dir)) {
            throw new IllegalArgumentException("Dirección no válida. Usa up o down");
        }

        Optional<Combo> comboOpt = comboRepository.findById(comboId);
        if (comboOpt.isEmpty()) {
            return false;
        }
        Combo combo = comboOpt.get();
        if (combo.getPreguntas() == null || combo.getPreguntas().isEmpty()) {
            return false;
        }

        PreguntaCombo actual = null;
        for (PreguntaCombo pc : combo.getPreguntas()) {
            if (pc != null && pc.getPregunta() != null && preguntaId.equals(pc.getPregunta().getId())) {
                actual = pc;
                break;
            }
        }
        if (actual == null) {
            return false;
        }

        int posActual = resolverPosicion(actual);
        int posDestino = "up".equals(dir) ? posActual - 1 : posActual + 1;
        if (posDestino < 1 || posDestino > 3) {
            throw new IllegalArgumentException("No se puede mover la pregunta más allá de las posiciones 1-3");
        }

        PreguntaCombo vecino = null;
        for (PreguntaCombo pc : combo.getPreguntas()) {
            if (pc == null || pc == actual || pc.getPregunta() == null) {
                continue;
            }
            if (resolverPosicion(pc) == posDestino) {
                vecino = pc;
                break;
            }
        }

        if (vecino != null) {
            vecino.setPosicion(posActual);
            preguntaComboRepository.save(vecino);
        }
        actual.setPosicion(posDestino);
        preguntaComboRepository.save(actual);
        entityManager.flush();
        return true;
    }

    /** Posición persistida o, si falta (datos legacy), inferida por factor. */
    private int resolverPosicion(PreguntaCombo pc) {
        if (pc.getPosicion() != null && pc.getPosicion() >= 1 && pc.getPosicion() <= 3) {
            return pc.getPosicion();
        }
        return posicionDesdeFactor(pc.getFactorMultiplicacion());
    }

    public void eliminar(Long id) {
        // Verificar que el combo existe
        Optional<Combo> comboOpt = comboRepository.findById(id);
        if (comboOpt.isEmpty()) {
            throw new IllegalArgumentException("Combo con ID " + id + " no encontrado");
        }

        Combo combo = comboOpt.get();

        // Verificar dependencias - no se puede eliminar si est? adjudicado o grabado (Admin sí puede)
        boolean esAdmin = authorizationService != null && authorizationService.isAdmin();
        if (!esAdmin && combo.getEstado() == Combo.EstadoCombo.adjudicado) {
            throw new IllegalArgumentException("No se puede eliminar el combo porque est? adjudicado a una jornada. Desas?gnalo primero.");
        }
        if (!esAdmin && combo.getEstado() == Combo.EstadoCombo.grabado) {
            throw new IllegalArgumentException("No se puede eliminar el combo porque est? grabado (asignado a concursantes). Desas?gnalo primero.");
        }

        // Verificar si hay concursantes usando este combo
        Long concursantesCount = entityManager.createQuery(
            "SELECT COUNT(c) FROM Concursante c WHERE c.combo.id = :comboId", Long.class)
            .setParameter("comboId", id)
            .getSingleResult();
        
        if (concursantesCount > 0) {
            throw new IllegalArgumentException("No se puede eliminar el combo porque est? siendo usado por " + 
                concursantesCount + " concursante(s). Desas?gnalo primero.");
        }

        // Verificar si est? en alguna jornada
        Long jornadasCount = entityManager.createQuery(
            "SELECT COUNT(a) FROM JornadaComboAsignacion a WHERE a.combo.id = :comboId", Long.class)
            .setParameter("comboId", id)
            .getSingleResult();
            
        if (jornadasCount > 0) {
            throw new IllegalArgumentException("No se puede eliminar el combo porque est? asignado a " + 
                jornadasCount + " jornada(s). Desas?gnalo primero.");
        }

        // UNDO: capturar todo lo que este borrado destruye o modifica, ANTES de tocarlo:
        // la fila del combo (se reinsertará con el mismo id), sus preguntas asociadas,
        // el historial que se borra y los estados que se liberan
        List<Map<String, Object>> accionesUndo = new ArrayList<>();
        Map<String, Object> filaCombo = undoService.snapshotFila("combos", id);
        if (filaCombo != null) {
            accionesUndo.add(UndoService.accionInsertarFila("combos", filaCombo));
        }
        // IDs desde BD (no solo lazy collection): sin FK real, el cascade JPA puede dejar huérfanos
        List<Long> preguntaIds = new ArrayList<>();
        for (Map<String, Object> fila : undoService.snapshotFilas("combos_preguntas", "combo_id", id)) {
            accionesUndo.add(UndoService.accionInsertarFila("combos_preguntas", fila));
            Object preguntaIdValor = fila.get("pregunta_id");
            if (preguntaIdValor instanceof Number) {
                preguntaIds.add(((Number) preguntaIdValor).longValue());
            }
        }
        for (Map<String, Object> fila : undoService.snapshotFilas("historial_jornadas", "combo_id", id)) {
            accionesUndo.add(UndoService.accionInsertarFila("historial_jornadas", fila));
        }
        if (combo.getPreguntas() != null) {
            for (PreguntaCombo pc : combo.getPreguntas()) {
                if (pc.getPregunta() == null || pc.getPregunta().getId() == null) {
                    continue;
                }
                Long preguntaId = pc.getPregunta().getId();
                if (!preguntaIds.contains(preguntaId)) {
                    preguntaIds.add(preguntaId);
                }
                Map<String, Object> camposPrevios = new HashMap<>();
                camposPrevios.put("estado", pc.getPregunta().getEstado() != null ? pc.getPregunta().getEstado().name() : null);
                camposPrevios.put("estado_disponibilidad", pc.getPregunta().getEstadoDisponibilidad() != null ? pc.getPregunta().getEstadoDisponibilidad().name() : null);
                accionesUndo.add(UndoService.accionActualizarCampos("preguntas", preguntaId, camposPrevios));
            }
        }

        // Antes de borrar el historial HIJO: si es derivado, anotar padre para limpiar marcas huérfanas
        Long comboPadreId = null;
        boolean eraDerivado = false;
        try {
            @SuppressWarnings("unchecked")
            List<Object> notasHijo = entityManager.createNativeQuery(
                    "SELECT notas FROM historial_jornadas WHERE combo_id = ? "
                        + "AND notas LIKE 'RECICLAJE_PARCIAL_COMBO_HIJO;%'")
                .setParameter(1, id)
                .getResultList();
            for (Object nota : notasHijo) {
                eraDerivado = true;
                if (comboPadreId == null && nota != null) {
                    comboPadreId = extraerComboPadreDesdeNotas(nota.toString());
                }
            }
        } catch (Exception e) {
            log.warn("Advertencia: no se pudo leer historial HIJO del combo " + id + ": " + e.getMessage());
        }

        // Eliminar registros del historial que referencian este combo (si la tabla existe)
        try {
            // Verificar si la tabla existe antes de intentar eliminar
            Object result = entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'historial_jornadas'")
                .getSingleResult();
            Long tableExists = ((Number) result).longValue();
            
            if (tableExists > 0) {
                entityManager.createNativeQuery(
                    "DELETE FROM historial_jornadas WHERE combo_id = ?")
                    .setParameter(1, id)
                    .executeUpdate();
            }
        } catch (Exception e) {
            // Si hay error al eliminar el historial, continuamos de todas formas
            log.warn("Advertencia: No se pudieron eliminar algunos registros del historial para el combo " + id + ": " + e.getMessage());
        }

        // El clear (orphanRemoval) va ANTES del DELETE nativo. Al revés, el flush
        // intenta borrar filas que el nativo ya quitó y Hibernate lanza
        // StaleStateException: el borrado entero hace rollback y las preguntas
        // se quedan usadas o bloqueadas por el enlace del padre.
        // La liberación va después: desvincular la pregunta mientras el
        // PreguntaCombo sigue gestionado provoca "detached entity passed to persist".
        borrarEnlacesCombo(combo);
        entityManager.flush();
        comboRepository.deleteById(id);
        entityManager.flush();

        if (eraDerivado) {
            // Conservar pregunta_usada_id e historial PADRE: sin esas marcas
            // esSobranteDeReciclaje deja de reconocer sobrantes y disponible+junction bloquea.
            preguntaService.liberarSiSoloQuedanEnCombo(preguntaIds, comboPadreId, id);
        } else {
            // Solo huérfanas: si siguen en otro combo/cuestionario, liberarSiQueda no fuerza
            preguntaService.liberarSiQuedanSinAsignacion(preguntaIds);
        }

        // UNDO: registrar el borrado como operación deshacible (reinserta con el mismo id)
        undoService.registrar("eliminar_combo", "Eliminar combo " + id, accionesUndo);
    }

    /**
     * Quita combos_preguntas del combo. Primero vacía la colección gestionada
     * para que orphanRemoval borre cada enlace una sola vez; el DELETE nativo
     * recoge filas que la colección no tuviera cargadas (no hay ON DELETE CASCADE).
     */
    void borrarEnlacesCombo(Combo combo) {
        if (combo == null) {
            return;
        }
        if (combo.getPreguntas() != null && !combo.getPreguntas().isEmpty()) {
            combo.getPreguntas().clear();
            entityManager.flush();
        }
        if (combo.getId() == null) {
            return;
        }
        entityManager.createNativeQuery("DELETE FROM combos_preguntas WHERE combo_id = ?")
            .setParameter(1, combo.getId())
            .executeUpdate();
    }

    private static Long extraerComboPadreDesdeNotas(String notas) {
        if (notas == null) {
            return null;
        }
        int idx = notas.indexOf("PADRE:");
        if (idx < 0) {
            return null;
        }
        String resto = notas.substring(idx + 6);
        StringBuilder numero = new StringBuilder();
        for (int i = 0; i < resto.length(); i++) {
            char c = resto.charAt(i);
            if (Character.isDigit(c)) {
                numero.append(c);
            } else {
                break;
            }
        }
        return numero.length() == 0 ? null : Long.valueOf(numero.toString());
    }

    public int limpiarPreguntasInvalidas(Long comboId) {
        // Ya no eliminamos preguntas basadas en el factor, ya que ahora es un campo de texto libre
        return 0;
    }

    private Map<String, Object> mapearComboListado(Long comboId) {
        try {
            return obtenerComboConSlots(comboId);
        } catch (Exception e) {
            log.error("Error al mapear combo {} para el listado: {}", comboId, e.getMessage(), e);
            return null;
        }
    }

    private List<Map<String, Object>> mapearCombosListado(List<Combo> pagina) {
        if (pagina == null || pagina.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> ids = new ArrayList<>();
        Map<Long, Combo> respaldo = new HashMap<>();
        for (Combo c : pagina) {
            if (c != null && c.getId() != null) {
                ids.add(c.getId());
                respaldo.putIfAbsent(c.getId(), c);
            }
        }
        return mapearCombosPorIds(ids, respaldo);
    }

    private List<Map<String, Object>> mapearCombosPorIds(List<Long> ids) {
        return mapearCombosPorIds(ids, new HashMap<>());
    }

    private List<Map<String, Object>> mapearCombosPorIds(List<Long> ids, Map<Long, Combo> respaldo) {
        if (ids == null || ids.isEmpty()) {
            return new ArrayList<>();
        }
        Map<Long, Combo> cargados = cargarCombosConPreguntas(ids);
        if (respaldo != null) {
            for (Map.Entry<Long, Combo> entrada : respaldo.entrySet()) {
                cargados.putIfAbsent(entrada.getKey(), entrada.getValue());
            }
        }
        Map<Long, Long> jornadas = jornadasDeCombos(ids);
        Map<Long, Object[]> historial = historialDeCombos(ids);
        List<Map<String, Object>> dtos = new ArrayList<>();
        for (Long id : ids) {
            Combo c = cargados.get(id);
            if (c == null) continue;
            try {
                Object[] fila = historial.get(id);
                Long reutilizadoId = null;
                String reutilizadoNombre = null;
                if (fila != null && fila.length >= 3 && fila[1] instanceof Number) {
                    reutilizadoId = ((Number) fila[1]).longValue();
                    reutilizadoNombre = fila[2] != null ? fila[2].toString() : null;
                }
                dtos.add(armarCabeceraCombo(c, jornadas.get(id), reutilizadoId, reutilizadoNombre));
            } catch (Exception e) {
                log.error("Error al mapear combo {} para el listado: {}", id, e.getMessage(), e);
            }
        }
        return dtos;
    }

    private Map<Long, Combo> cargarCombosConPreguntas(List<Long> ids) {
        Map<Long, Combo> map = new HashMap<>();
        try {
            List<?> filas = entityManager.createQuery(
                "SELECT DISTINCT c FROM Combo c " +
                "LEFT JOIN FETCH c.preguntas pc " +
                "LEFT JOIN FETCH pc.pregunta p " +
                "LEFT JOIN FETCH p.creacionUsuario " +
                "WHERE c.id IN :ids")
                .setParameter("ids", ids)
                .getResultList();
            for (Object fila : filas) {
                if (fila instanceof Combo) {
                    Combo c = (Combo) fila;
                    if (c.getId() != null) map.putIfAbsent(c.getId(), c);
                }
            }
        } catch (Exception e) {
            log.warn("No se pudo cargar la página de combos de una vez: " + e.getMessage());
        }
        return map;
    }

    private Map<Long, Long> jornadasDeCombos(List<Long> ids) {
        Map<Long, Long> map = new HashMap<>();
        try {
            List<?> filas = entityManager.createQuery(
                "SELECT a.combo.id, a.jornada.id FROM JornadaComboAsignacion a WHERE a.combo.id IN :ids")
                .setParameter("ids", ids)
                .getResultList();
            for (Object fila : filas) {
                if (!(fila instanceof Object[])) continue;
                Object[] cols = (Object[]) fila;
                if (cols.length < 2 || !(cols[0] instanceof Number) || !(cols[1] instanceof Number)) continue;
                map.putIfAbsent(((Number) cols[0]).longValue(), ((Number) cols[1]).longValue());
            }
        } catch (Exception ignored) {}
        return map;
    }

    private Map<Long, Object[]> historialDeCombos(List<Long> ids) {
        Map<Long, Object[]> map = new HashMap<>();
        try {
            List<?> filas = entityManager.createNativeQuery(
                "SELECT h.combo_id, h.jornada_id, j.nombre " +
                "FROM historial_jornadas h " +
                "JOIN jornadas j ON h.jornada_id = j.id " +
                "WHERE h.combo_id IN (:ids) AND h.estado_asignacion = 'reaprovechado' " +
                "ORDER BY h.fecha_asignacion DESC")
                .setParameter("ids", ids)
                .getResultList();
            for (Object fila : filas) {
                if (!(fila instanceof Object[])) continue;
                Object[] cols = (Object[]) fila;
                if (cols.length < 3 || !(cols[0] instanceof Number)) continue;
                map.putIfAbsent(((Number) cols[0]).longValue(), cols);
            }
        } catch (Exception e) {
            log.warn("No se pudo cargar el historial de la página de combos: " + e.getMessage());
        }
        return map;
    }

    private Map<String, Object> armarCabeceraCombo(Combo c, Long jornadaId, Long reutilizadoId, String reutilizadoNombre) {
        Map<String, Object> dto = new HashMap<>();
        dto.put("id", c.getId());
        dto.put("version", c.getVersion());
        dto.put("estado", c.getEstado());
        dto.put("tipo", c.getTipo());
        dto.put("tematica", c.getTematica());
        dto.put("notasDireccion", c.getNotasDireccion());
        dto.put("preguntaUsadaId", c.getPreguntaUsadaId());
        dto.put("preguntaNuevaId", preguntaNuevaIdParaMostrar(c));
        dto.put("fechaCreacion", c.getFechaCreacion() != null ? c.getFechaCreacion().toString() : null);
        if (jornadaId != null) {
            dto.put("jornadaAsignada", jornadaId);
        }
        if (reutilizadoId != null) {
            dto.put("reutilizadoDeJornadaId", reutilizadoId);
            dto.put("reutilizadoDeJornadaNombre", reutilizadoNombre);
            log.debug("[DTO-COMBO] Combo " + c.getId() + " | estado=" + c.getEstado() + " | jornada=" + jornadaId + " | reutilizadoDe=" + reutilizadoId);
        }
        ponerPreguntasEnDtoCombo(c, dto);
        return dto;
    }

    /**
     * Devuelve un combo con las preguntas mapeadas a DTOs con slot/hueco.
     */
    public Map<String, Object> obtenerComboConSlots(Long id) {
        Optional<Combo> opt = obtenerConPreguntas(id);
        if (opt.isEmpty()) return null;
        Combo c = opt.get();
        Map<String, Object> dto = new java.util.HashMap<>();
        dto.put("id", c.getId());
        dto.put("version", c.getVersion());
        dto.put("estado", c.getEstado());
        dto.put("tipo", c.getTipo());
        dto.put("tematica", c.getTematica());
        dto.put("notasDireccion", c.getNotasDireccion());
        dto.put("preguntaUsadaId", c.getPreguntaUsadaId());
        dto.put("preguntaNuevaId", preguntaNuevaIdParaMostrar(c));
        dto.put("fechaCreacion", c.getFechaCreacion() != null ? c.getFechaCreacion().toString() : null);
        // Jornada asignada (si existe)
        try {
            Long jornadaId = entityManager.createQuery(
                "SELECT a.jornada.id FROM JornadaComboAsignacion a WHERE a.combo.id = :id", Long.class)
                .setParameter("id", id)
                .setMaxResults(1)
                .getResultList()
                .stream().findFirst().orElse(null);
            if (jornadaId != null) {
                dto.put("jornadaAsignada", jornadaId);
            }
        } catch (Exception ignored) {}
        
        // Verificar si fue reutilizado de alguna jornada
        try {
            @SuppressWarnings("unchecked")
            java.util.List<Object[]> historialReutilizado = entityManager.createNativeQuery(
                "SELECT h.jornada_id, j.nombre " +
                "FROM historial_jornadas h " +
                "JOIN jornadas j ON h.jornada_id = j.id " +
                "WHERE h.combo_id = :cid AND h.estado_asignacion = 'reaprovechado' " +
                "ORDER BY h.fecha_asignacion DESC " +
                "LIMIT 1")
                .setParameter("cid", id)
                .getResultList();
            
            if (!historialReutilizado.isEmpty()) {
                Object[] registro = historialReutilizado.get(0);
                dto.put("reutilizadoDeJornadaId", ((Number) registro[0]).longValue());
                dto.put("reutilizadoDeJornadaNombre", (String) registro[1]);
                log.debug("[DTO-COMBO] Combo " + id + " | estado=" + c.getEstado() + " | jornada=" + dto.get("jornadaAsignada") + " | reutilizadoDe=" + dto.get("reutilizadoDeJornadaId"));
            }
        } catch (Exception e) {
            log.warn("[DTO-COMBO] ERROR al buscar historial para combo " + id);
        }
        
        ponerPreguntasEnDtoCombo(c, dto);
        return dto;
    }

    private void ponerPreguntasEnDtoCombo(Combo c, Map<String, Object> dto) {
        Set<PreguntaCombo> preguntasCombo = c.getPreguntas() == null ? Collections.emptySet() : c.getPreguntas();
        java.util.List<PreguntaCombo> preguntasValidas = new java.util.ArrayList<>();
        for (PreguntaCombo pc : preguntasCombo) {
            if (pc != null && pc.getPregunta() != null && pc.getPregunta().getId() != null) {
                preguntasValidas.add(pc);
            }
        }

        // Mapear preguntas a slots PM1, PM2, PM3
        java.util.Map<String, Object> mapPorSlot = new java.util.HashMap<>();
        
        // Mapear preguntas a su slot usando la posicion almacenada (si existe)
        // o fallback por orden de ID para datos legacy sin posicion
        boolean todosConPosicion = !preguntasValidas.isEmpty()
            && preguntasValidas.stream().allMatch(pc -> pc.getPosicion() != null);

        Long preguntaUsadaId = c.getPreguntaUsadaId();
        Long preguntaNuevaId = preguntaNuevaIdParaMostrar(c);
        if (todosConPosicion) {
            // Camino principal: usar posicion persistida — garantiza orden estable
            for (PreguntaCombo pc : preguntasValidas) {
                String slot = "PM" + pc.getPosicion();
                mapPorSlot.put(slot, dtoPreguntaCombo(pc, slot, preguntaUsadaId, preguntaNuevaId));
            }
        } else {
            // Fallback legacy: inferir slot desde el factor convencional (PM1=X2, PM2=X3, PM3=X/0)
            // antes de caer en orden por ID
            for (PreguntaCombo pc : preguntasValidas) {
                int pos = posicionDesdeFactor(pc.getFactorMultiplicacion());
                String slot = "PM" + pos;
                if (!mapPorSlot.containsKey(slot)) {
                    mapPorSlot.put(slot, dtoPreguntaCombo(pc, slot, preguntaUsadaId, preguntaNuevaId));
                }
            }
            // Si tras inferir por factor quedan colisiones sin resolver, asignar por ID
            if (mapPorSlot.size() < preguntasValidas.size()) {
                java.util.List<PreguntaCombo> sinSlot = new java.util.ArrayList<>();
                for (PreguntaCombo pc : preguntasValidas) {
                    int pos = posicionDesdeFactor(pc.getFactorMultiplicacion());
                    if (!mapPorSlot.containsKey("PM" + pos)) sinSlot.add(pc);
                }
                sinSlot.sort((a, b) -> a.getPregunta().getId().compareTo(b.getPregunta().getId()));
                java.util.List<String> libres = new java.util.ArrayList<>(java.util.Arrays.asList("PM1","PM2","PM3"));
                libres.removeAll(mapPorSlot.keySet());
                for (int i = 0; i < Math.min(sinSlot.size(), libres.size()); i++) {
                    PreguntaCombo pc = sinSlot.get(i);
                    String slot = libres.get(i);
                    mapPorSlot.put(slot, dtoPreguntaCombo(pc, slot, preguntaUsadaId, preguntaNuevaId));
                }
            }
        }
        
        // Asegurar los 3 slots PM
        java.util.List<Object> preguntasDTO = new java.util.ArrayList<>();
        for (String slot : java.util.Arrays.asList("PM1", "PM2", "PM3")) {
            if (mapPorSlot.containsKey(slot)) {
                preguntasDTO.add(mapPorSlot.get(slot));
            } else {
                // Slot vac?o
                Object vacio = new java.util.HashMap<>();
                ((Map<String, Object>) vacio).put("slot", slot);
                ((Map<String, Object>) vacio).put("pregunta", null);
                ((Map<String, Object>) vacio).put("factorMultiplicacion", null);
                preguntasDTO.add(vacio);
            }
        }
        dto.put("preguntas", preguntasDTO);
        // Asegurar coherencia con el flag por pregunta (puede haberse calculado antes).
        dto.put("preguntaNuevaId", preguntaNuevaId);
    }

    /**
     * Solo se muestra/marca la pregunta nueva si hay exactamente una respecto al padre.
     * Si hay más de una (o ninguna), no se pinta nada.
     */
    Long preguntaNuevaIdParaMostrar(Combo c) {
        if (c == null || c.getId() == null) {
            return null;
        }
        Long resuelta = resolverUnicaPreguntaNuevaPostReciclaje(c.getId());
        if (resuelta != null) {
            return resuelta;
        }
        // Si el combo es hijo y hay 0 o >1 nuevas, forzar null (aunque el campo esté sucio).
        if (esComboHijoReciclajeParcial(c.getId())) {
            return null;
        }
        return null;
    }

    private Map<String, Object> dtoPreguntaCombo(PreguntaCombo pc, String slot, Long preguntaUsadaId, Long preguntaNuevaId) {
        Map<String, Object> pcdto = new java.util.HashMap<>();
        pcdto.put("pregunta", mapPreguntaToDTO(pc.getPregunta()));
        pcdto.put("factorMultiplicacion", pc.getFactorMultiplicacion());
        pcdto.put("posicion", pc.getPosicion());
        pcdto.put("slot", slot);
        Long pid = pc.getPregunta() != null ? pc.getPregunta().getId() : null;
        pcdto.put("usada", preguntaUsadaId != null && preguntaUsadaId.equals(pid));
        pcdto.put("nueva", preguntaNuevaId != null && preguntaNuevaId.equals(pid));
        return pcdto;
    }

    private Map<String, Object> mapPreguntaToDTO(Pregunta p) {
        Map<String, Object> dto = new java.util.HashMap<>();
        if (p == null) {
            return dto;
        }
        dto.put("id", p.getId());
        dto.put("pregunta", p.getPregunta());
        dto.put("respuesta", p.getRespuesta());
        dto.put("tematica", p.getTematica());
        dto.put("nivel", p.getNivel() != null ? p.getNivel().name() : null);
        // La ficha del combo no debe pintar la usada que Hibernate tenga en memoria.
        preguntaService.sincronizarEstadoDesdeBase(p);
        dto.put("estado", p.getEstado() != null ? p.getEstado().name() : null);
        dto.put("estadoDisponibilidad", p.getEstadoDisponibilidad() != null ? p.getEstadoDisponibilidad().name() : null);
        dto.put("fuentes", p.getFuentes());
        dto.put("datosExtra", p.getDatosExtra());
        return dto;
    }

    /**
     * Valida que un combo est? en el estado esperado para prevenir conflictos de concurrencia
     */
    private void validarEstadoComboParaAsignacion(Long comboId, Combo.EstadoCombo estadoEsperado) {
        Optional<Combo> comboOpt = comboRepository.findById(comboId);
        if (comboOpt.isEmpty()) {
            throw new IllegalArgumentException("Combo con ID " + comboId + " no encontrado");
        }
        
        Combo combo = comboOpt.get();
        if (combo.getEstado() != estadoEsperado) {
            throw new IllegalStateException("El combo " + comboId + " no est? en estado '" + estadoEsperado + 
                "'. Estado actual: '" + combo.getEstado() + "'. Otro usuario pudo haberlo modificado.");
        }
    }

    /**
     * Cambia el estado de un combo de forma at?mica con validaci?n de concurrencia
     */
    @Transactional
    public boolean cambiarEstadoAtomico(Long comboId, Combo.EstadoCombo estadoActualEsperado, 
                                       Combo.EstadoCombo nuevoEstado) {
        // Usar query nativa para cambio at?mico con verificaci?n de estado
        int filasActualizadas = entityManager.createNativeQuery(
            "UPDATE combos SET estado = ? WHERE id = ? AND estado = ?")
            .setParameter(1, nuevoEstado.name())
            .setParameter(2, comboId)
            .setParameter(3, estadoActualEsperado.name())
            .executeUpdate();
            
        if (filasActualizadas == 0) {
            throw new IllegalStateException("No se pudo cambiar el estado del combo " + comboId + 
                " porque otro usuario lo modific? simult?neamente. Estado esperado: " + estadoActualEsperado);
        }
        
        return true;
    }

    /**
     * Verifica y reserva las preguntas de un combo de forma atómica
     * @param preguntaIdsConFactores Map de ID de pregunta -> factor multiplicaci?n
     * @return true si todas las preguntas fueron reservadas exitosamente
     * @throws IllegalArgumentException si alguna pregunta no est? disponible
     */
    @Transactional
    public boolean verificarYReservarPreguntasComboAtomico(Map<Long, Integer> preguntaIdsConFactores) {
        // Normalizar IDs: quitar nulos y duplicados para evitar falsos positivos de validaci?n
        java.util.List<Long> preguntaIds = new java.util.ArrayList<>();
        java.util.Set<Long> vistos = new java.util.LinkedHashSet<>();
        for (Long id : preguntaIdsConFactores.keySet()) {
            if (id == null) continue;
            if (vistos.add(id)) {
                preguntaIds.add(id);
            }
        }
        
        if (preguntaIds.isEmpty()) {
            return true;
        }
        
        // PASO 1: Verificar que todas las preguntas existen y est?n en estado correcto
        List<Pregunta> preguntas = preguntaRepository.findAllById(preguntaIds);
        
        if (preguntas.size() != preguntaIds.size()) {
            // Construir lista expl?cita de IDs faltantes para facilitar el debug
            java.util.Set<Long> encontrados = new java.util.HashSet<>();
            for (Pregunta p : preguntas) {
                if (p != null && p.getId() != null) {
                    encontrados.add(p.getId());
                }
            }
            java.util.List<Long> faltantes = new java.util.ArrayList<>();
            for (Long id : preguntaIds) {
                if (id != null && !encontrados.contains(id)) {
                    faltantes.add(id);
                }
            }
            String detalle = faltantes.isEmpty()
                ? ""
                : " (IDs faltantes: " + faltantes + ")";
            throw new IllegalArgumentException("Una o m?s preguntas no fueron encontradas" + detalle);
        }
        
        // Verificar el estado de cada pregunta (promover 'verificada' -> 'aprobada' si aplica)
        for (Pregunta pregunta : preguntas) {
            preguntaService.sincronizarEstadoDesdeBase(pregunta);
            boolean reutilizable = preguntaService.esSobranteDeReciclaje(pregunta.getId())
                || (pregunta.getEstadoDisponibilidad() != null && pregunta.getEstadoDisponibilidad().esLiberada());
            Pregunta.EstadoPregunta estadoActual = pregunta.getEstado();
            if (estadoActual != null && estadoActual.esVerificada()) {
                entityManager.createNativeQuery(
                        "UPDATE preguntas SET estado = 'aprobada' WHERE id = ? AND estado = 'verificada'")
                    .setParameter(1, pregunta.getId())
                    .executeUpdate();
                pregunta.setEstado(Pregunta.EstadoPregunta.aprobada);
            } else if (estadoActual == null || !estadoActual.esAprobada()) {
                if (reutilizable) {
                    pregunta.setEstado(Pregunta.EstadoPregunta.aprobada);
                    pregunta.setEstadoDisponibilidad(Pregunta.EstadoDisponibilidad.liberada);
                } else {
                    throw new IllegalArgumentException("La pregunta " + pregunta.getId()
                        + " no está aprobada/verificada (estado: "
                        + (estadoActual != null ? estadoActual.name() : "null") + ")");
                }
            }
            
            if (pregunta.getEstadoDisponibilidad() != null
                    && !pregunta.getEstadoDisponibilidad().permiteReasignacion()) {
                throw new IllegalArgumentException(mensajePreguntaNoAsignable(pregunta));
            }
            if (preguntaService.bloqueaReasignacionPorEnlace(pregunta.getId(), pregunta.getEstadoDisponibilidad())) {
                throw new IllegalArgumentException(
                    "La pregunta " + pregunta.getId() + " ya está asignada a otro cuestionario o combo y no se puede volver a usar");
            }
            
        }
        entityManager.flush();
        
        // PASO 2: Reservar todas las preguntas AT?MICAMENTE con una sola query
        String preguntaIdsStr = preguntaIds.stream()
            .map(String::valueOf)
            .reduce((a, b) -> a + "," + b)
            .orElse("");
            
        int preguntasReservadas = entityManager.createNativeQuery(
            "UPDATE preguntas SET estado = 'usada', estado_disponibilidad = 'usada' " +
            "WHERE id IN (" + preguntaIdsStr + ") " +
            "AND (estado_disponibilidad IN ('disponible', 'liberada') OR estado_disponibilidad IS NULL) " +
            "AND estado = 'aprobada'"
        ).executeUpdate();
        
        // PASO 3: Verificar que se reservaron TODAS las preguntas
        if (preguntasReservadas != preguntaIds.size()) {
            // Rollback - alguna pregunta fue tomada por otro usuario
            throw new IllegalStateException("Conflicto de concurrencia: " + (preguntaIds.size() - preguntasReservadas) + 
                " pregunta(s) fueron reservadas por otro usuario. Por favor, verifica la disponibilidad e intenta nuevamente.");
        }
        
        return true;
    }

    /**
     * Libera m?ltiples preguntas de combo at?micamente
     */
    @Transactional
    public void liberarPreguntasComboAtomico(List<Long> preguntaIds) {
        if (preguntaIds == null || preguntaIds.isEmpty()) return;
        
        String preguntaIdsStr = preguntaIds.stream()
            .filter(java.util.Objects::nonNull)
            .distinct()
            .map(String::valueOf)
            .reduce((a, b) -> a + "," + b)
            .orElse("");
            
        entityManager.createNativeQuery(
            "UPDATE preguntas SET estado = 'aprobada', estado_disponibilidad = 'liberada' " +
            "WHERE id IN (" + preguntaIdsStr + ") AND estado_disponibilidad = 'usada'"
        ).executeUpdate();
    }

    /**
     * Crea un combo con m?ltiples preguntas de forma at?mica
     */
    @Transactional
    public Combo crearComboDesdeDTO(CrearComboDTO dto, Usuario usuario) {
        // PASO 1: Preparar mapa de preguntas con factores
        Map<Long, Integer> preguntaIdsConFactores = new java.util.HashMap<>();
        for (CrearComboDTO.PreguntaMultiplicadoraDTO pm : dto.getPreguntasMultiplicadoras()) {
            String factor = pm.getFactor();
            if (factor == null || factor.trim().isEmpty()) {
                factor = "1";
            }
            // Extraer el n?mero del factor (X2 -> 2, X3 -> 3, X -> 1)
            String numeroFactor = factor.replaceAll("[^0-9]", "");
            if (numeroFactor.isEmpty()) {
                numeroFactor = "1"; // Si no hay n?mero, usar 1
            }
            preguntaIdsConFactores.put(pm.getId(), Integer.valueOf(numeroFactor));
        }
        
        // PASO 2: VERIFICACI?N Y RESERVA AT?MICA de todas las preguntas
        try {
            verificarYReservarPreguntasComboAtomico(preguntaIdsConFactores);
        } catch (IllegalStateException e) {
            // Error de concurrencia - mensaje espec?fico
            throw new IllegalArgumentException("Error de concurrencia al reservar preguntas: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            // Error de validaci?n - reenviar tal como est?
            throw e;
        }
        
        // PASO 3: Crear el combo (las preguntas ya est?n reservadas)
        Combo combo = new Combo();
        combo.setCreacionUsuario(usuario);
        // Usar el estado del DTO si se proporciona, sino usar "borrador" por defecto
        if (dto.getEstado() != null && !dto.getEstado().trim().isEmpty()) {
            try {
                combo.setEstado(EstadoCombo.valueOf(dto.getEstado()));
            } catch (IllegalArgumentException e) {
                combo.setEstado(EstadoCombo.borrador); // Si el estado no es válido, usar borrador
            }
        } else {
            combo.setEstado(EstadoCombo.borrador);
        }
        combo.setNivel(NivelCombo.NORMAL);
        combo.setTipo(Combo.TipoCombo.valueOf(dto.getTipo()));
        combo.setTematica(dto.getTematica());
        combo.setNotasDireccion(dto.getNotasDireccion());
        combo = comboRepository.save(combo);

        // PASO 4: Crear las relaciones pregunta-combo (preguntas ya reservadas)
        // Iteramos sobre la lista del DTO para preservar el orden y asignar posicion 1,2,3
        try {
            java.util.List<CrearComboDTO.PreguntaMultiplicadoraDTO> pmList = dto.getPreguntasMultiplicadoras();
            for (int idx = 0; idx < pmList.size(); idx++) {
                CrearComboDTO.PreguntaMultiplicadoraDTO pmDto = pmList.get(idx);
                Long preguntaId = pmDto.getId();
                String factorStr = pmDto.getFactor();
                if (factorStr == null || factorStr.trim().isEmpty()) factorStr = "1";
                String numeroFactor = factorStr.replaceAll("[^0-9]", "");
                if (numeroFactor.isEmpty()) numeroFactor = "1";
                
                Pregunta pregunta = preguntaRepository.findById(preguntaId)
                    .orElseThrow(() -> new IllegalArgumentException("Pregunta no encontrada: " + preguntaId));
                
                PreguntaCombo pc = new PreguntaCombo();
                PreguntaCombo.PreguntaComboId id = new PreguntaCombo.PreguntaComboId();
                id.setPreguntaId(preguntaId);
                id.setComboId(combo.getId());
                
                pc.setId(id);
                pc.setPregunta(pregunta);
                pc.setCombo(combo);
                pc.setFactorMultiplicacion(numeroFactor);
                pc.setPosicion(idx + 1); // PM1=1, PM2=2, PM3=3
                
                preguntaComboRepository.save(pc);
                // Nota: La pregunta ya fue marcada como 'usada' en verificarYReservarPreguntasComboAtomico()
            }
            return comboRepository.findById(combo.getId()).orElse(combo);
        } catch (Exception e) {
            // En caso de error, liberar las preguntas reservadas
            liberarPreguntasComboAtomico(new java.util.ArrayList<>(preguntaIdsConFactores.keySet()));
            // Eliminar el combo creado
            comboRepository.deleteById(combo.getId());
            throw new RuntimeException("Error al crear relaciones pregunta-combo: " + e.getMessage());
        }
    }

    /**
     * Infiere la posicion (1=PM1, 2=PM2, 3=PM3) a partir del factor almacenado.
     * Convención: PM1=X2 ("2"), PM2=X3 ("3"), PM3=X ("0" o "1").
     */
    private int posicionDesdeFactor(String factor) {
        if (factor == null) return 3;
        String f = factor.trim();
        // Formato numérico directo ("2", "3", "0", "1")
        if ("2".equals(f)) return 1;
        if ("3".equals(f)) return 2;
        if ("0".equals(f) || "1".equals(f)) return 3;
        // Formato texto ("X2", "X3", "X")
        String num = f.replaceAll("[^0-9]", "");
        if ("2".equals(num)) return 1;
        if ("3".equals(num)) return 2;
        return 3; // "X" sin número → PM3
    }

    /**
     * Obtiene las preguntas de un combo espec?fico
     */
    public List<Map<String, Object>> obtenerPreguntasCombo(Long comboId) {
        Combo combo = comboRepository.findById(comboId)
            .orElseThrow(() -> new IllegalArgumentException("Combo no encontrado con ID: " + comboId));
        
        List<Map<String, Object>> preguntas = new java.util.ArrayList<>();
        
        if (combo.getPreguntas() != null) {
            for (PreguntaCombo pc : combo.getPreguntas()) {
                Pregunta pregunta = pc.getPregunta();
                if (pregunta == null) {
                    continue;
                }
                Map<String, Object> preguntaMap = new java.util.HashMap<>();
                preguntaMap.put("id", pregunta.getId());
                preguntaMap.put("pregunta", pregunta.getPregunta());
                preguntaMap.put("respuesta", pregunta.getRespuesta());
                preguntaMap.put("tematica", pregunta.getTematica());
                preguntaMap.put("nivel", pregunta.getNivel() != null ? pregunta.getNivel().name() : null);
                preguntaMap.put("factor", pc.getFactorMultiplicacion());
                preguntaMap.put("datosExtra", pregunta.getDatosExtra());
                preguntaMap.put("posicion", pc.getPosicion());
                preguntaMap.put("usada", combo.getPreguntaUsadaId() != null
                    && combo.getPreguntaUsadaId().equals(pregunta.getId()));
                preguntas.add(preguntaMap);
            }
        }
        
        return preguntas;
    }

    private String mensajePreguntaNoAsignable(Pregunta pregunta) {
        Long id = pregunta.getId();
        Pregunta.EstadoDisponibilidad disp = pregunta.getEstadoDisponibilidad();
        if (disp != null && disp.esUsada()) {
            return "La pregunta " + id + " ya está asignada a otro cuestionario o combo y no se puede volver a usar";
        }
        if (disp != null && disp.esDescartada()) {
            return "La pregunta " + id + " está descartada y no se puede asignar";
        }
        return "La pregunta " + id + " no está disponible para asignar (disponibilidad: " + disp + ")";
    }
} 