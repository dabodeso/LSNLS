package com.lsnls.service;

import com.lsnls.dto.ConcursanteDTO;
import com.lsnls.entity.Concursante;
import com.lsnls.entity.Cuestionario;
import com.lsnls.entity.Combo;
import com.lsnls.entity.Jornada;
import com.lsnls.entity.Programa;
import com.lsnls.entity.ProgramaConcursante;
import com.lsnls.repository.ConcursanteRepository;
import com.lsnls.repository.ProgramaConcursanteRepository;
import com.lsnls.repository.CuestionarioRepository;
import com.lsnls.repository.ComboRepository;
import com.lsnls.repository.JornadaRepository;
import com.lsnls.repository.ProgramaRepository;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.jpa.domain.Specification;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

@Service
public class ConcursanteService {

    @Autowired
    private ConcursanteRepository concursanteRepository;

    @Autowired
    private CuestionarioRepository cuestionarioRepository;

    @Autowired
    private ComboRepository comboRepository;

    @Autowired
    private JornadaRepository jornadaRepository;

    @Autowired
    private ProgramaRepository programaRepository;

    @Autowired
    private ProgramaConcursanteRepository programaConcursanteRepository;
    
    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private CuestionarioService cuestionarioService;

    @Autowired
    private ComboService comboService;

    @Autowired
    private JornadaService jornadaService;

    @Autowired
    private UndoService undoService;

    @Autowired
    private AuthorizationService authorizationService;

    @Value("${upload.directory}")
    private String uploadDirectory;

    public List<ConcursanteDTO> findAll() {
        return concursanteRepository.findAll().stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    public Page<ConcursanteDTO> findAllPaginated(Pageable pageable) {
        return concursanteRepository.findAll(pageable)
                .map(this::convertToDTO);
    }

    public Page<ConcursanteDTO> findAllPaginatedWithFilters(Pageable pageable,
            String numeroConcursante, String estado, String jornada, String lugar, String numeroPrograma,
            String duracionFinalMin, String duracionFinalMax, String valoracionFinal, String bonico, String busqueda) {
        Specification<Concursante> spec = Specification.where(null);

        if (numeroConcursante != null && !numeroConcursante.isBlank()) {
            // Coincidencia exacta: "12" no debe devolver 1245
            try {
                Integer numeroExacto = Integer.valueOf(numeroConcursante.trim());
                spec = spec.and((root, cq, cb) -> cb.equal(root.get("numeroConcursante"), numeroExacto));
            } catch (NumberFormatException e) {
                spec = spec.and((root, cq, cb) -> cb.disjunction());
            }
        }
        if (estado != null && !estado.isBlank()) {
            spec = spec.and((root, cq, cb) -> cb.equal(root.get("estado"), estado));
        }
        if (jornada != null && !jornada.isBlank()) {
            spec = spec.and((root, cq, cb) -> {
                try {
                    // si es numérico, comparar por id
                    Long jid = Long.valueOf(jornada);
                    return cb.equal(root.join("jornada", javax.persistence.criteria.JoinType.LEFT).get("id"), jid);
                } catch (NumberFormatException e) {
                    // si no, comparar por nombre like
                    return cb.like(cb.lower(root.join("jornada", javax.persistence.criteria.JoinType.LEFT).get("nombre")), "%" + jornada.toLowerCase() + "%");
                }
            });
        }
        if (lugar != null && !lugar.isBlank()) {
            spec = spec.and((root, cq, cb) -> cb.like(cb.lower(root.get("lugar")), "%" + lugar.toLowerCase() + "%"));
        }
        if (numeroPrograma != null && !numeroPrograma.isBlank()) {
            spec = spec.and((root, cq, cb) -> cb.like(root.get("numeroPrograma").as(String.class), "%" + numeroPrograma + "%"));
        }
        if (duracionFinalMin != null && !duracionFinalMin.isBlank()) {
            spec = spec.and((root, cq, cb) -> {
                javax.persistence.criteria.Expression<String> df = root.get("duracionFinal").as(String.class);
                javax.persistence.criteria.Expression<String> dd = root.get("duracionDireccion").as(String.class);
                javax.persistence.criteria.Expression<String> dg = root.get("duracion").as(String.class);
                javax.persistence.criteria.Predicate p1 = cb.and(cb.isNotNull(df), cb.greaterThanOrEqualTo(df, duracionFinalMin));
                javax.persistence.criteria.Predicate p2 = cb.and(cb.isNull(df), cb.isNotNull(dd), cb.greaterThanOrEqualTo(dd, duracionFinalMin));
                javax.persistence.criteria.Predicate p3 = cb.and(cb.isNull(df), cb.isNull(dd), cb.isNotNull(dg), cb.greaterThanOrEqualTo(dg, duracionFinalMin));
                return cb.or(p1, p2, p3);
            });
        }
        if (duracionFinalMax != null && !duracionFinalMax.isBlank()) {
            spec = spec.and((root, cq, cb) -> {
                javax.persistence.criteria.Expression<String> df = root.get("duracionFinal").as(String.class);
                javax.persistence.criteria.Expression<String> dd = root.get("duracionDireccion").as(String.class);
                javax.persistence.criteria.Expression<String> dg = root.get("duracion").as(String.class);
                javax.persistence.criteria.Predicate p1 = cb.and(cb.isNotNull(df), cb.lessThanOrEqualTo(df, duracionFinalMax));
                javax.persistence.criteria.Predicate p2 = cb.and(cb.isNull(df), cb.isNotNull(dd), cb.lessThanOrEqualTo(dd, duracionFinalMax));
                javax.persistence.criteria.Predicate p3 = cb.and(cb.isNull(df), cb.isNull(dd), cb.isNotNull(dg), cb.lessThanOrEqualTo(dg, duracionFinalMax));
                return cb.or(p1, p2, p3);
            });
        }
        if (valoracionFinal != null && !valoracionFinal.isBlank()) {
            spec = spec.and((root, cq, cb) -> cb.equal(root.get("valoracionFinal"), valoracionFinal));
        }
        if (bonico != null && !bonico.isBlank()) {
            spec = spec.and((root, cq, cb) -> {
                if ("vacio".equalsIgnoreCase(bonico)) {
                    return cb.or(cb.isNull(root.get("bonico")), cb.equal(root.get("bonico"), ""));
                } else if ("contenido".equalsIgnoreCase(bonico)) {
                    return cb.and(cb.isNotNull(root.get("bonico")), cb.notEqual(root.get("bonico"), ""));
                }
                return cb.conjunction();
            });
        }
        if (busqueda != null && !busqueda.isBlank()) {
            final String like = "%" + busqueda.toLowerCase() + "%";
            spec = spec.and((root, cq, cb) -> cb.like(cb.lower(root.get("nombre")), like));
        }

        Page<Concursante> page = concursanteRepository.findAll(spec, pageable);
        return page.map(this::convertToDTO);
    }

    public ConcursanteDTO findById(Long id) {
        return concursanteRepository.findById(id)
                .map(this::convertToDTO)
                .orElse(null);
    }

    @Transactional
    public ConcursanteDTO create(ConcursanteDTO concursanteDTO) {
        Concursante concursante = convertToEntity(concursanteDTO);
        concursante.setEstado(normalizarEstadoConcursante(concursante.getEstado()));
        aplicarRestriccionProgramacionAlCrear(concursante);
        validarDuracionesYEstado(concursante);

        // Siempre el siguiente al máximo actual (no acepta número del cliente).
        asegurarNumerosConcursanteFaltantes();
        concursante.setNumeroConcursante(generarSiguienteNumeroConcursante());
        
        // Si se asignó un cuestionario, verificar si ya está asignado a otro concursante y desasignarlo
        if (concursante.getCuestionario() != null) {
            Cuestionario cuestionario = concursante.getCuestionario();
            
            // Verificar si el cuestionario ya está asignado a otro concursante
            @SuppressWarnings("unchecked")
            List<Concursante> concursantesConMismoCuestionario = entityManager.createQuery(
                "SELECT c FROM Concursante c WHERE c.cuestionario.id = :cuestionarioId"
            )
            .setParameter("cuestionarioId", cuestionario.getId())
            .getResultList();
            
            // Si está asignado a otro concursante, lanzar error
            if (!concursantesConMismoCuestionario.isEmpty()) {
                Concursante otroConcursante = concursantesConMismoCuestionario.get(0);
                throw new RuntimeException("El cuestionario " + cuestionario.getId() + 
                    " ya está asignado al concursante " + otroConcursante.getNumeroConcursante() + 
                    " (" + otroConcursante.getNombre() + "). Debe desasignarlo primero antes de asignarlo a otro concursante.");
            }
            
            // Validar que el cuestionario esté en estado válido para asignación
            // Permitir aprobado, adjudicado y grabado (grabado puede estar siendo reasignado)
            if (cuestionario.getEstado() != Cuestionario.EstadoCuestionario.aprobado && 
                cuestionario.getEstado() != Cuestionario.EstadoCuestionario.adjudicado &&
                cuestionario.getEstado() != Cuestionario.EstadoCuestionario.grabado) {
                throw new RuntimeException("Solo se pueden asignar cuestionarios en estado 'aprobado', 'adjudicado' o 'grabado'. El cuestionario " + 
                                         cuestionario.getId() + " está en estado: " + cuestionario.getEstado());
            }
            
            // Cambiar estado a 'grabado' cuando se asigna a un concursante (solo si no está ya en grabado)
            if (cuestionario.getEstado() != Cuestionario.EstadoCuestionario.grabado) {
                cuestionario.setEstado(Cuestionario.EstadoCuestionario.grabado);
                cuestionarioRepository.save(cuestionario);
            }
        }
        
        // Si se asignó un combo, verificar si ya está asignado a otro concursante y desasignarlo
        if (concursante.getCombo() != null) {
            Combo combo = concursante.getCombo();
            validarComboDerivadoParaJornada(concursante.getJornada(), combo);
            
            // Verificar si el combo ya está asignado a otro concursante
            @SuppressWarnings("unchecked")
            List<Concursante> concursantesConMismoCombo = entityManager.createQuery(
                "SELECT c FROM Concursante c WHERE c.combo.id = :comboId"
            )
            .setParameter("comboId", combo.getId())
            .getResultList();
            
            // Si está asignado a otro concursante, lanzar error
            if (!concursantesConMismoCombo.isEmpty()) {
                Concursante otroConcursante = concursantesConMismoCombo.get(0);
                throw new RuntimeException("El combo " + combo.getId() + 
                    " ya está asignado al concursante " + otroConcursante.getNumeroConcursante() + 
                    " (" + otroConcursante.getNombre() + "). Debe desasignarlo primero antes de asignarlo a otro concursante.");
            }
            
            // Validar que el combo esté en estado válido para asignación
            // Permitir aprobado, adjudicado y grabado (grabado puede estar siendo reasignado)
            if (combo.getEstado() != Combo.EstadoCombo.aprobado && 
                combo.getEstado() != Combo.EstadoCombo.adjudicado &&
                combo.getEstado() != Combo.EstadoCombo.grabado) {
                throw new RuntimeException("Solo se pueden asignar combos en estado 'aprobado', 'adjudicado' o 'grabado'. El combo " + 
                                         combo.getId() + " está en estado: " + combo.getEstado());
            }
            
            // Cambiar estado a 'grabado' cuando se asigna a un concursante (solo si no está ya en grabado)
            if (combo.getEstado() != Combo.EstadoCombo.grabado) {
                combo.setEstado(Combo.EstadoCombo.grabado);
                comboRepository.save(combo);
            }
        }
        
        concursante = concursanteRepository.save(concursante);
        return convertToDTO(concursante);
    }

    /**
     * Siguiente número = MAX(numero_concursante) + 1.
     * No rellena huecos de borrados; el id puede quedar desfasado y eso es esperado.
     * Protegido con synchronized frente a creaciones concurrentes.
     */
    private synchronized Integer generarSiguienteNumeroConcursante() {
        Integer maxNumero = concursanteRepository.findMaxNumeroConcursante();
        return (maxNumero != null) ? maxNumero + 1 : 1;
    }

    /** Asigna número correlativo a concursantes que lo perdieron (p. ej. por un update antiguo). */
    private synchronized void asegurarNumerosConcursanteFaltantes() {
        List<Concursante> sinNumero = concursanteRepository.findByNumeroConcursanteIsNullOrderByIdAsc();
        if (sinNumero.isEmpty()) {
            return;
        }
        int siguiente = generarSiguienteNumeroConcursante();
        for (Concursante c : sinNumero) {
            c.setNumeroConcursante(siguiente++);
            concursanteRepository.save(c);
        }
    }

    @Transactional
    public ConcursanteDTO update(Long id, ConcursanteDTO concursanteDTO) {
        Concursante concursante = concursanteRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Concursante no encontrado"));
        exigirPuedeEditarConcursante(concursante);

        Integer numeroProgramaOrig = concursante.getNumeroPrograma();
        Integer ordenEscaletaOrig = concursante.getOrdenEscaleta();
        Integer numeroConcursanteOrig = concursante.getNumeroConcursante();
        String estadoOrig = concursante.getEstado();
        String bonicoOrig = concursante.getBonico();
        String duracionDireccionOrig = concursante.getDuracionDireccion();
        String duracionFinalOrig = concursante.getDuracionFinal();
        String momentosDestacadosOrig = concursante.getMomentosDestacados();
        String valoracionFinalOrig = concursante.getValoracionFinal();

        // Obtener el cuestionario anterior para comparar
        Cuestionario cuestionarioAnterior = concursante.getCuestionario();
        
        // Obtener el combo anterior para comparar
        Combo comboAnterior = concursante.getCombo();
        
        // El número solo se asigna al crear; aquí se conserva (el formulario no lo envía y lo borraba).
        BeanUtils.copyProperties(concursanteDTO, concursante, "id", "version", "numeroConcursante");
        if (concursanteDTO.getVersion() != null) {
            concursante.setVersion(concursanteDTO.getVersion());
        }
        concursante.setNumeroConcursante(numeroConcursanteOrig);
        restaurarProgramacionSiNoAutorizado(concursante, numeroProgramaOrig, ordenEscaletaOrig, estadoOrig, bonicoOrig,
                duracionDireccionOrig, duracionFinalOrig, momentosDestacadosOrig, valoracionFinalOrig);
        if (concursanteDTO.getOrdenEscaleta() == null) {
            concursante.setOrdenEscaleta(ordenEscaletaOrig);
        }
        concursante.setEstado(normalizarEstadoConcursante(concursante.getEstado()));
        validarDuracionesYEstado(concursante);
        
        // Si se asignó un cuestionario nuevo, cambiar su estado a grabado
        if (concursante.getCuestionario() != null && 
            (cuestionarioAnterior == null || !cuestionarioAnterior.getId().equals(concursante.getCuestionario().getId()))) {
            Cuestionario cuestionario = concursante.getCuestionario();
            if (cuestionario.getEstado() == Cuestionario.EstadoCuestionario.adjudicado) {
                cuestionario.setEstado(Cuestionario.EstadoCuestionario.grabado);
                cuestionarioRepository.save(cuestionario);
            }
        }
        
        // Si se asignó un combo nuevo, cambiar su estado a grabado
        if (concursante.getCombo() != null && 
            (comboAnterior == null || !comboAnterior.getId().equals(concursante.getCombo().getId()))) {
            Combo combo = concursante.getCombo();
            if (combo.getEstado() == Combo.EstadoCombo.adjudicado) {
                combo.setEstado(Combo.EstadoCombo.grabado);
                comboRepository.save(combo);
            }
        }
        
        // Manejar cuestionario con lógica de estados
        if (concursanteDTO.getCuestionarioId() != null) {
            Cuestionario cuestionarioNuevo = cuestionarioRepository.findById(concursanteDTO.getCuestionarioId())
                    .orElseThrow(() -> new RuntimeException("Cuestionario no encontrado: " + concursanteDTO.getCuestionarioId()));
            
            // Solo cambiar estado si es un cuestionario diferente al anterior
            if (cuestionarioAnterior == null || !cuestionarioAnterior.getId().equals(cuestionarioNuevo.getId())) {
                // Si había un cuestionario anterior, restaurar su estado a 'aprobado'
                if (cuestionarioAnterior != null && cuestionarioAnterior.getEstado() == Cuestionario.EstadoCuestionario.grabado) {
                    cuestionarioAnterior.setEstado(Cuestionario.EstadoCuestionario.aprobado);
                    cuestionarioRepository.save(cuestionarioAnterior);
                }
                
                // Verificar si el cuestionario ya está asignado a otro concursante
                @SuppressWarnings("unchecked")
                List<Concursante> concursantesConMismoCuestionario = entityManager.createQuery(
                    "SELECT c FROM Concursante c WHERE c.cuestionario.id = :cuestionarioId AND c.id != :concursanteId"
                )
                .setParameter("cuestionarioId", cuestionarioNuevo.getId())
                .setParameter("concursanteId", id)
                .getResultList();
                
                // Si está asignado a otro concursante, lanzar error
                if (!concursantesConMismoCuestionario.isEmpty()) {
                    Concursante otroConcursante = concursantesConMismoCuestionario.get(0);
                    throw new RuntimeException("El cuestionario " + cuestionarioNuevo.getId() + 
                        " ya está asignado al concursante " + otroConcursante.getNumeroConcursante() + 
                        " (" + otroConcursante.getNombre() + "). Debe desasignarlo primero antes de asignarlo a otro concursante.");
                }
                
                // Validar que el cuestionario esté en estado válido para asignación
                // Permitir aprobado, adjudicado y grabado (grabado puede estar siendo reasignado)
                if (cuestionarioNuevo.getEstado() != Cuestionario.EstadoCuestionario.aprobado && 
                    cuestionarioNuevo.getEstado() != Cuestionario.EstadoCuestionario.adjudicado &&
                    cuestionarioNuevo.getEstado() != Cuestionario.EstadoCuestionario.grabado) {
                    throw new RuntimeException("Solo se pueden asignar cuestionarios en estado 'aprobado', 'adjudicado' o 'grabado'. El cuestionario " + 
                                             cuestionarioNuevo.getId() + " está en estado: " + cuestionarioNuevo.getEstado());
                }
                
                // Cambiar estado a 'grabado' cuando se asigna a un concursante (solo si no está ya en grabado)
                if (cuestionarioNuevo.getEstado() != Cuestionario.EstadoCuestionario.grabado) {
                    cuestionarioNuevo.setEstado(Cuestionario.EstadoCuestionario.grabado);
                    cuestionarioRepository.save(cuestionarioNuevo);
                }
            }
            
            concursante.setCuestionario(cuestionarioNuevo);
        } else {
            // Si se desasigna el cuestionario, restaurar su estado a 'aprobado'
            if (cuestionarioAnterior != null && cuestionarioAnterior.getEstado() == Cuestionario.EstadoCuestionario.grabado) {
                cuestionarioAnterior.setEstado(Cuestionario.EstadoCuestionario.aprobado);
                cuestionarioRepository.save(cuestionarioAnterior);
            }
            concursante.setCuestionario(null);
        }
        
        // Manejar combo con lógica de estados
        if (concursanteDTO.getComboId() != null) {
            Combo comboNuevo = comboRepository.findById(concursanteDTO.getComboId())
                    .orElseThrow(() -> new RuntimeException("Combo no encontrado: " + concursanteDTO.getComboId()));
            validarComboDerivadoParaJornada(concursante.getJornada(), comboNuevo);
            
            // Solo cambiar estado si es un combo diferente al anterior
            if (comboAnterior == null || !comboAnterior.getId().equals(comboNuevo.getId())) {
                // Si había un combo anterior, restaurar su estado a 'aprobado'
                if (comboAnterior != null && comboAnterior.getEstado() == Combo.EstadoCombo.grabado) {
                    comboAnterior.setEstado(Combo.EstadoCombo.aprobado);
                    comboRepository.save(comboAnterior);
                }
                
                // Verificar si el combo ya está asignado a otro concursante
                @SuppressWarnings("unchecked")
                List<Concursante> concursantesConMismoCombo = entityManager.createQuery(
                    "SELECT c FROM Concursante c WHERE c.combo.id = :comboId AND c.id != :concursanteId"
                )
                .setParameter("comboId", comboNuevo.getId())
                .setParameter("concursanteId", id)
                .getResultList();
                
                // Si está asignado a otro concursante, lanzar error
                if (!concursantesConMismoCombo.isEmpty()) {
                    Concursante otroConcursante = concursantesConMismoCombo.get(0);
                    throw new RuntimeException("El combo " + comboNuevo.getId() + 
                        " ya está asignado al concursante " + otroConcursante.getNumeroConcursante() + 
                        " (" + otroConcursante.getNombre() + "). Debe desasignarlo primero antes de asignarlo a otro concursante.");
                }
                
                // Validar que el combo esté en estado válido para asignación
                // Permitir aprobado, adjudicado y grabado (grabado puede estar siendo reasignado)
                if (comboNuevo.getEstado() != Combo.EstadoCombo.aprobado && 
                    comboNuevo.getEstado() != Combo.EstadoCombo.adjudicado &&
                    comboNuevo.getEstado() != Combo.EstadoCombo.grabado) {
                    throw new RuntimeException("Solo se pueden asignar combos en estado 'aprobado', 'adjudicado' o 'grabado'. El combo " + 
                                             comboNuevo.getId() + " está en estado: " + comboNuevo.getEstado());
                }
                
                // Cambiar estado a 'grabado' cuando se asigna a un concursante (solo si no está ya en grabado)
                if (comboNuevo.getEstado() != Combo.EstadoCombo.grabado) {
                    comboNuevo.setEstado(Combo.EstadoCombo.grabado);
                    comboRepository.save(comboNuevo);
                }
            }
            
            concursante.setCombo(comboNuevo);
        } else {
            // Si se desasigna el combo, restaurar su estado a 'aprobado'
            if (comboAnterior != null && comboAnterior.getEstado() == Combo.EstadoCombo.grabado) {
                comboAnterior.setEstado(Combo.EstadoCombo.aprobado);
                comboRepository.save(comboAnterior);
            }
            concursante.setCombo(null);
        }
        
        concursante = concursanteRepository.save(concursante);
        if (comboAnterior != null
                && (concursante.getCombo() == null || !comboAnterior.getId().equals(concursante.getCombo().getId()))) {
            eliminarComboDerivadoAbandonado(concursante, comboAnterior);
        }
        return convertToDTO(concursante);
    }

    private void validarComboDerivadoParaJornada(Jornada jornada, Combo combo) {
        if (!jornadaService.esComboDerivado(combo.getId())) {
            return;
        }
        if (!jornadaService.comboDerivadoNoAsignable(combo)) {
            return;
        }
        if (jornada != null && jornadaService.jornadaContieneCombo(jornada, combo.getId())) {
            return;
        }
        if (jornada != null && jornadaService.esComboDerivadoDeJornada(jornada.getId(), combo.getId())) {
            return;
        }
        throw new IllegalStateException("El combo reciclado no pertenece a la jornada del concursante.");
    }

    private void eliminarComboDerivadoAbandonado(Concursante concursante, Combo comboAnterior) {
        Jornada jornada = concursante.getJornada();
        if (jornada == null || !jornadaService.esComboDerivadoDeJornada(jornada.getId(), comboAnterior.getId())) {
            return;
        }
        // Reutiliza cancelarReciclaje: limpia historial HIJO/PADRE, pregunta_usada_id del padre
        // y libera preguntas que solo estaban en el hijo.
        jornadaService.cancelarReciclajeCombo(jornada.getId(), comboAnterior.getId());
    }

    @Transactional
    public void delete(Long id) {
        // Verificar que el concursante existe
        Concursante concursante = concursanteRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Concursante con ID " + id + " no encontrado"));
        
        // Verificar si está asignado a un programa
        if (concursante.getNumeroPrograma() != null) {
            throw new IllegalArgumentException("No se puede eliminar el concursante porque está asignado al programa " + 
                concursante.getNumeroPrograma() + ". Desasígnalo del programa primero.");
        }

        // UNDO: capturar la fila del concursante (se reinsertará con el mismo id)
        // y los estados de cuestionario/combo antes de restaurarlos
        List<Map<String, Object>> accionesUndo = new java.util.ArrayList<>();
        Map<String, Object> filaConcursante = undoService.snapshotFila("concursantes", id);
        if (filaConcursante != null) {
            accionesUndo.add(UndoService.accionInsertarFila("concursantes", filaConcursante));
        }
        if (concursante.getCuestionario() != null) {
            accionesUndo.add(UndoService.accionActualizarCampos("cuestionarios", concursante.getCuestionario().getId(),
                java.util.Collections.singletonMap("estado",
                    concursante.getCuestionario().getEstado() != null ? concursante.getCuestionario().getEstado().name() : null)));
        }
        if (concursante.getCombo() != null) {
            accionesUndo.add(UndoService.accionActualizarCampos("combos", concursante.getCombo().getId(),
                java.util.Collections.singletonMap("estado",
                    concursante.getCombo().getEstado() != null ? concursante.getCombo().getEstado().name() : null)));
        }

        // Restaurar estado del cuestionario si estaba grabado
        if (concursante.getCuestionario() != null && 
            concursante.getCuestionario().getEstado() == Cuestionario.EstadoCuestionario.grabado) {
            concursante.getCuestionario().setEstado(Cuestionario.EstadoCuestionario.aprobado);
            cuestionarioRepository.save(concursante.getCuestionario());
        }
        
        // Restaurar estado del combo si estaba grabado
        if (concursante.getCombo() != null && 
            concursante.getCombo().getEstado() == Combo.EstadoCombo.grabado) {
            concursante.getCombo().setEstado(Combo.EstadoCombo.aprobado);
            comboRepository.save(concursante.getCombo());
        }
        
        concursanteRepository.deleteById(id);

        // UNDO: registrar el borrado como operación deshacible
        undoService.registrar("eliminar_concursante",
            "Eliminar concursante " + (concursante.getNombre() != null ? "'" + concursante.getNombre() + "'" : id),
            accionesUndo);
    }

    public List<ConcursanteDTO> findByEstado(String estado) {
        return concursanteRepository.findByEstado(estado).stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    public List<ConcursanteDTO> findByProgramaId(Long programaId) {
        if (programaId == null) {
            return List.of();
        }
        Integer numeroPrograma = programaId.intValue();
        Map<Long, Integer> ordenPorConcursante = new LinkedHashMap<>();
        for (ProgramaConcursante enlace : programaConcursanteRepository
                .findByProgramaIdOrderByOrdenEscaletaAscIdAsc(programaId)) {
            ordenPorConcursante.put(enlace.getConcursanteId(), enlace.getOrdenEscaleta());
        }
        for (Concursante concursante : concursanteRepository
                .findByNumeroProgramaOrderByNumeroConcursanteAsc(numeroPrograma)) {
            ordenPorConcursante.putIfAbsent(concursante.getId(), concursante.getOrdenEscaleta());
        }
        if (ordenPorConcursante.isEmpty()) {
            return List.of();
        }
        Map<Long, Concursante> porId = concursanteRepository.findAllById(ordenPorConcursante.keySet()).stream()
                .collect(Collectors.toMap(Concursante::getId, concursante -> concursante));
        List<ConcursanteDTO> resultado = new ArrayList<>();
        ordenPorConcursante.entrySet().stream()
                .sorted(Comparator.comparing(entrada -> entrada.getValue() == null ? Integer.MAX_VALUE : entrada.getValue()))
                .forEach(entrada -> {
                    Concursante concursante = porId.get(entrada.getKey());
                    if (concursante == null) {
                        return;
                    }
                    ConcursanteDTO dto = convertToDTO(concursante);
                    dto.setNumeroPrograma(numeroPrograma);
                    dto.setOrdenEscaleta(entrada.getValue());
                    resultado.add(dto);
                });
        return resultado;
    }

    public List<ConcursanteDTO> findConcursantesSinPrograma() {
        return concursanteRepository.findByNumeroProgramaIsNull().stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    public Page<ConcursanteDTO> findConcursantesSinProgramaPaginated(Pageable pageable) {
        return concursanteRepository.findByNumeroProgramaIsNull(pageable)
                .map(this::convertToDTO);
    }

    public Page<ConcursanteDTO> findConcursantesSinProgramaPaginated(Pageable pageable, String busqueda) {
        return findConcursantesSinProgramaPaginated(pageable, busqueda, null, null);
    }

    public Page<ConcursanteDTO> findConcursantesSinProgramaPaginated(Pageable pageable, String busqueda, String estado) {
        return findConcursantesSinProgramaPaginated(pageable, busqueda, estado, null);
    }

    public Page<ConcursanteDTO> findConcursantesSinProgramaPaginated(Pageable pageable, String busqueda, String estado, Integer programaId) {
        // programaId se ignora: el picker solo muestra no asignados a ningún programa.
        SalidasConcursante.Filtro filtro = SalidasConcursante.interpretar(estado);
        return concursanteRepository.findDisponiblesParaProgramaWithSearch(
                pageable, busqueda, filtro.estado, filtro.salidas)
                .map(this::convertToDTO);
    }

    public Page<ConcursanteDTO> findDisponiblesParaRepetido(Pageable pageable, String busqueda, String estado, Long repetidoId) {
        SalidasConcursante.Filtro filtro = SalidasConcursante.interpretar(estado);
        return concursanteRepository.findDisponiblesParaRepetido(
                pageable, busqueda, filtro.estado, repetidoId, filtro.salidas)
                .map(this::convertToDTO);
    }

    public ConcursanteDTO copiarDto(Concursante concursante) {
        return convertToDTO(concursante);
    }

    @Transactional
    public ConcursanteDTO asignarAPrograma(Long concursanteId, Long programaId) {
        return asignarAPrograma(concursanteId, programaId, null);
    }

    @Transactional
    public ConcursanteDTO asignarAPrograma(Long concursanteId, Long programaId, Integer posicion) {
        Concursante concursante = concursanteRepository.findById(concursanteId)
                .orElseThrow(() -> new RuntimeException("Concursante no encontrado"));
        if (!esEstadoAsignableAPrograma(concursante.getEstado())) {
            throw new IllegalArgumentException("Solo se pueden añadir a programas concursantes en estado grabado, editado o emitido.");
        }

        Programa programa = programaRepository.findById(programaId)
                .orElseThrow(() -> new RuntimeException("Programa no encontrado"));
        exigirProgramaNoEmitido(programa, "añadir concursantes a");
        exigirNoAsignadoAOtroPrograma(concursante, programaId);

        Integer numeroPrograma = programaId.intValue();
        Integer posicionAsignada = posicion;
        Map<Long, Integer> ocupacion = mapaOrdenPrograma(programaId);
        ocupacion.remove(concursanteId);

        if (posicionAsignada != null) {
            if (posicionAsignada < 1 || posicionAsignada > 3) {
                throw new RuntimeException("La posición debe estar entre 1 y 3");
            }
            if (ocupacion.containsValue(posicionAsignada)) {
                throw new RuntimeException("La posición " + posicionAsignada + " ya está ocupada en este programa");
            }
        } else {
            java.util.Set<Integer> usadas = ocupacion.values().stream()
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
            for (int i = 1; i <= 3; i++) {
                if (!usadas.contains(i)) {
                    posicionAsignada = i;
                    break;
                }
            }
            if (posicionAsignada == null) {
                throw new RuntimeException("El programa ya tiene ocupadas las 3 posiciones de concursante");
            }
        }

        concursante.setNumeroPrograma(numeroPrograma);
        concursante.setOrdenEscaleta(posicionAsignada);
        // No cambiar estado al asignar: grabado/editado/emitido se conservan tal cual.
        concursante = concursanteRepository.save(concursante);
        upsertEnlacePrograma(programaId, concursanteId, posicionAsignada);
        return convertToDTO(concursante);
    }

    @Transactional
    public ConcursanteDTO desasignarDePrograma(Long concursanteId) {
        return desasignarDePrograma(concursanteId, null);
    }

    /**
     * Quita al concursante del programa indicado (o del de su ficha si no se pasa id).
     * Limpia ficha ({@code numero_programa}/{@code orden_escaleta}) y fila en
     * {@code programas_concursantes}; el listado lee ambas fuentes.
     */
    @Transactional
    public ConcursanteDTO desasignarDePrograma(Long concursanteId, Long programaId) {
        Concursante concursante = concursanteRepository.findById(concursanteId)
                .orElseThrow(() -> new RuntimeException("Concursante no encontrado"));

        Long programaObjetivo = programaId;
        if (programaObjetivo == null && concursante.getNumeroPrograma() != null) {
            programaObjetivo = concursante.getNumeroPrograma().longValue();
        }

        if (programaObjetivo != null) {
            programaRepository.findById(programaObjetivo)
                    .ifPresent(programa -> exigirProgramaNoEmitido(programa, "quitar concursantes de"));
            programaConcursanteRepository.deleteByProgramaIdAndConcursanteId(programaObjetivo, concursanteId);
            if (concursante.getNumeroPrograma() != null
                    && concursante.getNumeroPrograma().longValue() == programaObjetivo.longValue()) {
                concursante.setNumeroPrograma(null);
                concursante.setOrdenEscaleta(null);
                aplicarEstadoAlDesasignarDePrograma(concursante);
            }
        } else {
            concursante.setNumeroPrograma(null);
            concursante.setOrdenEscaleta(null);
            aplicarEstadoAlDesasignarDePrograma(concursante);
        }

        concursante = concursanteRepository.save(concursante);
        return convertToDTO(concursante);
    }

    /** Un concursante solo puede estar en un programa normal a la vez. */
    private void exigirNoAsignadoAOtroPrograma(Concursante concursante, Long programaId) {
        if (concursante.getNumeroPrograma() != null
                && concursante.getNumeroPrograma().longValue() != programaId.longValue()) {
            throw new IllegalArgumentException("El concursante ya está asignado a otro programa.");
        }
        for (ProgramaConcursante enlace : programaConcursanteRepository.findByConcursanteId(concursante.getId())) {
            if (enlace.getProgramaId() != null && !enlace.getProgramaId().equals(programaId)) {
                throw new IllegalArgumentException("El concursante ya está asignado a otro programa.");
            }
        }
    }

    private void upsertEnlacePrograma(Long programaId, Long concursanteId, Integer ordenEscaleta) {
        if (programaId == null || concursanteId == null || ordenEscaleta == null) {
            return;
        }
        List<ProgramaConcursante> enlaces = programaConcursanteRepository.findByConcursanteId(concursanteId);
        ProgramaConcursante enlace = null;
        for (ProgramaConcursante candidato : enlaces) {
            if (programaId.equals(candidato.getProgramaId())) {
                enlace = candidato;
                break;
            }
        }
        if (enlace == null) {
            enlace = new ProgramaConcursante();
            enlace.setProgramaId(programaId);
            enlace.setConcursanteId(concursanteId);
        }
        enlace.setOrdenEscaleta(ordenEscaleta);
        programaConcursanteRepository.save(enlace);
    }

    /**
     * Mueve un concursante una posición arriba/abajo dentro de un programa.
     * Si hay otro concursante en el destino, intercambia el orden de escaleta.
     */
    @Transactional
    public ConcursanteDTO moverPosicionEnPrograma(Long concursanteId, Long programaId, String direccion) {
        exigirProgramacionDireccion("el orden de escaleta");
        if (direccion == null) {
            throw new IllegalArgumentException("La dirección es obligatoria (up o down)");
        }
        String dir = direccion.trim().toLowerCase();
        if (!"up".equals(dir) && !"down".equals(dir)) {
            throw new IllegalArgumentException("Dirección no válida. Usa up o down");
        }

        Programa programa = programaRepository.findById(programaId)
                .orElseThrow(() -> new RuntimeException("Programa no encontrado"));
        exigirProgramaNoEmitido(programa, "reordenar concursantes de");

        Map<Long, Integer> ordenPorConcursante = mapaOrdenPrograma(programaId);
        Integer posActual = ordenPorConcursante.get(concursanteId);
        if (posActual == null) {
            throw new RuntimeException("El concursante no está asignado a este programa");
        }

        int posDestino = "up".equals(dir) ? posActual - 1 : posActual + 1;
        if (posDestino < 1 || posDestino > 3) {
            throw new IllegalArgumentException("No se puede mover el concursante más allá de las posiciones 1-3");
        }

        Long vecinoId = null;
        for (Map.Entry<Long, Integer> entrada : ordenPorConcursante.entrySet()) {
            if (entrada.getValue() != null && entrada.getValue() == posDestino
                    && !concursanteId.equals(entrada.getKey())) {
                vecinoId = entrada.getKey();
                break;
            }
        }

        Concursante actual = concursanteRepository.findById(concursanteId)
                .orElseThrow(() -> new RuntimeException("Concursante no encontrado"));
        actualizarOrdenEnFichaSiCorresponde(actual, programaId, posDestino);

        if (vecinoId != null) {
            Concursante vecino = concursanteRepository.findById(vecinoId)
                    .orElseThrow(() -> new RuntimeException("Concursante vecino no encontrado"));
            actualizarOrdenEnFichaSiCorresponde(vecino, programaId, posActual);
        }

        intercambiarOrdenEnlacesPrograma(programaId, concursanteId, vecinoId, posActual, posDestino);

        ConcursanteDTO dto = convertToDTO(actual);
        dto.setNumeroPrograma(programaId.intValue());
        dto.setOrdenEscaleta(posDestino);
        return dto;
    }

    private Map<Long, Integer> mapaOrdenPrograma(Long programaId) {
        Integer numeroPrograma = programaId.intValue();
        Map<Long, Integer> ordenPorConcursante = new LinkedHashMap<>();
        for (ProgramaConcursante enlace : programaConcursanteRepository
                .findByProgramaIdOrderByOrdenEscaletaAscIdAsc(programaId)) {
            ordenPorConcursante.put(enlace.getConcursanteId(), enlace.getOrdenEscaleta());
        }
        for (Concursante concursante : concursanteRepository
                .findByNumeroProgramaOrderByNumeroConcursanteAsc(numeroPrograma)) {
            ordenPorConcursante.putIfAbsent(concursante.getId(), concursante.getOrdenEscaleta());
        }
        return ordenPorConcursante;
    }

    private void actualizarOrdenEnFichaSiCorresponde(Concursante concursante, Long programaId, int nuevoOrden) {
        if (concursante.getNumeroPrograma() != null
                && concursante.getNumeroPrograma().intValue() == programaId.intValue()) {
            concursante.setOrdenEscaleta(nuevoOrden);
            concursanteRepository.save(concursante);
        }
    }

    private void intercambiarOrdenEnlacesPrograma(
            Long programaId, Long concursanteId, Long vecinoId, int posActual, int posDestino) {
        List<ProgramaConcursante> enlaces = programaConcursanteRepository
                .findByProgramaIdOrderByOrdenEscaletaAscIdAsc(programaId);
        ProgramaConcursante enlaceActual = null;
        ProgramaConcursante enlaceVecino = null;
        for (ProgramaConcursante enlace : enlaces) {
            if (concursanteId.equals(enlace.getConcursanteId())) {
                enlaceActual = enlace;
            } else if (vecinoId != null && vecinoId.equals(enlace.getConcursanteId())) {
                enlaceVecino = enlace;
            }
        }
        if (enlaceActual == null && enlaceVecino == null) {
            return;
        }
        if (enlaceActual != null) {
            enlaceActual.setOrdenEscaleta(0);
            programaConcursanteRepository.save(enlaceActual);
            entityManager.flush();
        }
        if (enlaceVecino != null) {
            enlaceVecino.setOrdenEscaleta(posActual);
            programaConcursanteRepository.save(enlaceVecino);
            entityManager.flush();
        }
        if (enlaceActual != null) {
            enlaceActual.setOrdenEscaleta(posDestino);
            programaConcursanteRepository.save(enlaceActual);
            entityManager.flush();
        }
    }

    @Transactional
    public ConcursanteDTO asignarAJornada(Long concursanteId, Long jornadaId) {
        Concursante concursante = concursanteRepository.findById(concursanteId)
                .orElseThrow(() -> new RuntimeException("Concursante no encontrado"));
        exigirPuedeEditarConcursante(concursante);
        
        // Verificar que la jornada existe
        Jornada jornada = jornadaRepository.findById(jornadaId)
                .orElseThrow(() -> new RuntimeException("Jornada no encontrada"));
        
        // Validar que la jornada esté en un estado válido para asignación
        // Permitir jornadas en cualquier estado (preparacion, lista, en_grabacion, completada, archivada)
        // No hay restricción de estado para jornadas
        
        // Si ya tenía una jornada asignada distinta, comprobar antes de cambiar
        if (concursante.getJornada() != null && !concursante.getJornada().getId().equals(jornadaId)) {
            validarPuedeDesasignarJornada(concursante);
            concursante.setJornada(null);
            concursante = concursanteRepository.save(concursante);
        }
        
        concursante.setJornada(jornada);
        concursante = concursanteRepository.save(concursante);
        return convertToDTO(concursante);
    }

    @Transactional
    public ConcursanteDTO desasignarDeJornada(Long concursanteId) {
        Concursante concursante = concursanteRepository.findById(concursanteId)
                .orElseThrow(() -> new RuntimeException("Concursante no encontrado"));
        exigirPuedeEditarConcursante(concursante);

        validarPuedeDesasignarJornada(concursante);
        
        concursante.setJornada(null);
        concursante = concursanteRepository.save(concursante);
        return convertToDTO(concursante);
    }

    private void validarPuedeDesasignarJornada(Concursante concursante) {
        if (concursante.getCuestionario() != null || concursante.getCombo() != null) {
            throw new IllegalArgumentException(
                "No se puede quitar la jornada mientras el concursante tenga cuestionario o combo asignado. Desasígnalos primero.");
        }
    }

    public ConcursanteDTO updateCampo(Long id, Map<String, Object> campo) {
        Concursante concursante = concursanteRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Concursante no encontrado con id: " + id));
        exigirPuedeEditarConcursante(concursante);
        
        for (Map.Entry<String, Object> entry : campo.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            
            switch (key) {
                case "resultado":
                    if (value != null) {
                        try {
                            Integer resultadoInt = Integer.valueOf(value.toString());
                            concursante.setResultado(resultadoInt);
                        } catch (NumberFormatException e) {
                            throw new RuntimeException("El campo resultado debe ser un número entero");
                        }
                    } else {
                        concursante.setResultado(null);
                    }
                    break;
                case "estado":
                    exigirProgramacionDireccion("el estado");
                    if (concursante.getNumeroPrograma() != null) {
                        throw new IllegalArgumentException(
                            "El estado del concursante no se puede cambiar mientras esté asignado a un programa.");
                    }
                    concursante.setEstado(normalizarEstadoConcursante(value != null ? value.toString() : null));
                    break;
                case "numeroPrograma":
                    exigirProgramacionDireccion("el número de programa");
                    concursante.setNumeroPrograma(value != null && !value.toString().isBlank()
                        ? Integer.valueOf(value.toString()) : null);
                    break;
                case "ordenEscaleta":
                    exigirProgramacionDireccion("el orden de escaleta");
                    concursante.setOrdenEscaleta(value != null && !value.toString().isBlank()
                        ? Integer.valueOf(value.toString()) : null);
                    break;
                case "bonico":
                    exigirProgramacionDireccion("bonico");
                    concursante.setBonico(value != null ? value.toString() : null);
                    break;
                case "duracion":
                    concursante.setDuracion(value != null ? value.toString() : null);
                    break;
                case "duracionDireccion":
                    exigirProgramacionDireccion("la duración de dirección");
                    concursante.setDuracionDireccion(value != null ? value.toString() : null);
                    break;
                case "duracionFinal":
                    exigirProgramacionDireccion("la duración final");
                    concursante.setDuracionFinal(value != null ? value.toString() : null);
                    break;
                case "premio":
                    concursante.setPremio(value != null ? new BigDecimal(value.toString()) : null);
                    break;
                case "foto":
                    concursante.setFoto((String) value);
                    break;
                case "momentosDestacados":
                    exigirProgramacionDireccion("los momentos destacados");
                    concursante.setMomentosDestacados((String) value);
                    break;
                case "factorX":
                    concursante.setFactorX((String) value);
                    break;
                case "valoracionFinal":
                    exigirProgramacionDireccion("la valoración final");
                    concursante.setValoracionFinal((String) value);
                    break;
                case "creditosEspeciales":
                    concursante.setCreditosEspeciales((String) value);
                    break;
                case "xusoker":
                    concursante.setXusoker((String) value);
                    break;
                case "recP1":
                    concursante.setRecP1(value != null ? value.toString() : null);
                    break;
                case "recP2":
                    concursante.setRecP2(value != null ? value.toString() : null);
                    break;
                case "recP3":
                    concursante.setRecP3(value != null ? value.toString() : null);
                    break;
                case "recP4":
                    concursante.setRecP4(value != null ? value.toString() : null);
                    break;
                case "recP5":
                    concursante.setRecP5(value != null ? value.toString() : null);
                    break;
            }
        }
        validarDuracionesYEstado(concursante);
        concursante = concursanteRepository.save(concursante);
        return convertToDTO(concursante);
    }

    private void aplicarRestriccionProgramacionAlCrear(Concursante concursante) {
        if (authorizationService.canEditProgramacionConcursante()) {
            return;
        }
        concursante.setNumeroPrograma(null);
        concursante.setOrdenEscaleta(null);
        concursante.setBonico(null);
        concursante.setEstado("grabado");
        concursante.setDuracionDireccion(null);
        concursante.setDuracionFinal(null);
        concursante.setMomentosDestacados(null);
        concursante.setValoracionFinal(null);
    }

    private void restaurarProgramacionSiNoAutorizado(Concursante concursante,
            Integer numeroPrograma, Integer ordenEscaleta, String estado, String bonico,
            String duracionDireccion, String duracionFinal, String momentosDestacados, String valoracionFinal) {
        if (authorizationService.canEditProgramacionConcursante()) {
            return;
        }
        concursante.setNumeroPrograma(numeroPrograma);
        concursante.setOrdenEscaleta(ordenEscaleta);
        concursante.setEstado(estado);
        concursante.setBonico(bonico);
        concursante.setDuracionDireccion(duracionDireccion);
        concursante.setDuracionFinal(duracionFinal);
        concursante.setMomentosDestacados(momentosDestacados);
        concursante.setValoracionFinal(valoracionFinal);
    }

    private void exigirPuedeEditarConcursante(Concursante concursante) {
        if (!authorizationService.canEditConcursante(concursante.getEstado())) {
            String estado = concursante.getEstado() != null ? concursante.getEstado() : "sin estado";
            throw new org.springframework.security.access.AccessDeniedException(
                "No puedes editar un concursante en estado " + estado + ".");
        }
    }

    private void exigirProgramacionDireccion(String campo) {
        if (!authorizationService.canEditProgramacionConcursante()) {
            throw new org.springframework.security.access.AccessDeniedException(
                "Solo Dirección o Admin pueden modificar " + campo + ".");
        }
    }

    private void validarDuracionesYEstado(Concursante concursante) {
        validarFormatoDuracion(concursante.getDuracion(), "duración de grabación");
        validarFormatoDuracion(concursante.getDuracionDireccion(), "duración de dirección");
        validarFormatoDuracion(concursante.getDuracionFinal(), "duración final");
        if ("editado".equalsIgnoreCase(concursante.getEstado())
                && !tieneDuracionEfectiva(concursante)) {
            throw new IllegalArgumentException(
                "No se puede marcar como editado sin una duración válida de grabación, dirección o final.");
        }
    }

    private boolean esEstadoAsignableAPrograma(String estado) {
        if (estado == null || estado.isBlank()) {
            return false;
        }
        String normalizado = estado.trim().toLowerCase();
        return "grabado".equals(normalizado)
            || "editado".equals(normalizado)
            || "emitido".equals(normalizado);
    }

    private void exigirProgramaNoEmitido(Programa programa, String accion) {
        if (programa != null && programa.getEstado() == Programa.EstadoPrograma.emitido
                && (authorizationService == null || !authorizationService.isAdmin())) {
            throw new IllegalArgumentException("No se pueden " + accion + " un programa emitido.");
        }
    }

    /**
     * Al quitar del programa solo se degrada programado → editado.
     * grabado (y el resto) se deja igual: no se promociona a editado.
     */
    private void aplicarEstadoAlDesasignarDePrograma(Concursante concursante) {
        String estado = normalizarEstadoConcursante(concursante.getEstado());
        if ("programado".equals(estado)) {
            concursante.setEstado("editado");
        }
    }

    private String normalizarEstadoConcursante(String estado) {
        if (estado == null || estado.isBlank() || "borrador".equalsIgnoreCase(estado.trim())) {
            return "grabado";
        }
        return estado.trim().toLowerCase();
    }

    private void validarFormatoDuracion(String duracion, String campo) {
        if (duracion != null && !duracion.trim().isEmpty() && !duracion.trim().matches("^\\d{1,3}:[0-5]\\d$")) {
            throw new IllegalArgumentException("La " + campo + " debe tener formato MM:SS.");
        }
    }

    private boolean tieneDuracionEfectiva(Concursante concursante) {
        return esDuracionValida(concursante.getDuracionFinal())
            || esDuracionValida(concursante.getDuracionDireccion())
            || esDuracionValida(concursante.getDuracion());
    }

    private boolean esDuracionValida(String duracion) {
        return duracion != null && duracion.trim().matches("^\\d{1,3}:[0-5]\\d$");
    }

    private ConcursanteDTO convertToDTO(Concursante concursante) {
        ConcursanteDTO dto = new ConcursanteDTO();
        BeanUtils.copyProperties(concursante, dto);
        
        if (concursante.getCuestionario() != null) {
            dto.setCuestionarioId(concursante.getCuestionario().getId());
        }
        
        if (concursante.getCombo() != null) {
            dto.setComboId(concursante.getCombo().getId());
            
            // Verificar si el combo ha sido reciclado para esta jornada
            if (concursante.getJornada() != null && concursante.getJornada().getId() != null) {
                try {
                    Long count = entityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM historial_jornadas WHERE jornada_id = :jid AND combo_id = :cid AND estado_asignacion = 'reaprovechado'")
                        .setParameter("jid", concursante.getJornada().getId())
                        .setParameter("cid", concursante.getCombo().getId())
                        .getSingleResult() instanceof Number ? ((Number) entityManager.createNativeQuery(
                            "SELECT COUNT(*) FROM historial_jornadas WHERE jornada_id = :jid AND combo_id = :cid AND estado_asignacion = 'reaprovechado'")
                            .setParameter("jid", concursante.getJornada().getId())
                            .setParameter("cid", concursante.getCombo().getId())
                            .getSingleResult()).longValue() : 0L;
                    dto.setComboReciclado(count != null && count > 0);
                } catch (Exception e) {
                    // Si hay error, asumir que no está reciclado
                    dto.setComboReciclado(false);
                }
            } else {
                dto.setComboReciclado(false);
            }
        } else {
            dto.setComboReciclado(false);
        }
        
        if (concursante.getJornada() != null) {
            dto.setJornadaId(concursante.getJornada().getId());
            dto.setJornadaNombre(concursante.getJornada().getNombre());
        }
        
        return dto;
    }

    private Concursante convertToEntity(ConcursanteDTO dto) {
        Concursante concursante = new Concursante();
        BeanUtils.copyProperties(dto, concursante, "id", "cuestionarioId", "comboId", "jornadaId", "jornadaNombre");
        
        if (dto.getCuestionarioId() != null) {
            Cuestionario cuestionario = cuestionarioRepository.findById(dto.getCuestionarioId())
                    .orElseThrow(() -> new RuntimeException("Cuestionario no encontrado: " + dto.getCuestionarioId()));
            concursante.setCuestionario(cuestionario);
        }

        if (dto.getComboId() != null) {
            Combo combo = comboRepository.findById(dto.getComboId())
                    .orElseThrow(() -> new RuntimeException("Combo no encontrado: " + dto.getComboId()));
            concursante.setCombo(combo);
        }
        
        if (dto.getJornadaId() != null) {
            Jornada jornada = jornadaRepository.findById(dto.getJornadaId())
                    .orElseThrow(() -> new RuntimeException("Jornada no encontrada: " + dto.getJornadaId()));
            concursante.setJornada(jornada);
        }
        
        return concursante;
    }

    @Transactional
    public String subirFoto(Long concursanteId, MultipartFile file) throws IOException {
        // Validar el archivo
        if (file.isEmpty()) {
            throw new RuntimeException("El archivo está vacío");
        }
        
        // Validar tipo de archivo
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new RuntimeException("El archivo debe ser una imagen");
        }
        
        // Buscar el concursante
        Concursante concursante = concursanteRepository.findById(concursanteId)
                .orElseThrow(() -> new RuntimeException("Concursante no encontrado"));
        exigirPuedeEditarConcursante(concursante);
        
        // Crear directorio si no existe (ruta absoluta/normalizada para evitar cwd ambiguo)
        Path uploadPath = Paths.get(uploadDirectory).toAbsolutePath().normalize();
        if (!Files.exists(uploadPath)) {
            Files.createDirectories(uploadPath);
        }
        if (!Files.isDirectory(uploadPath) || !Files.isWritable(uploadPath)) {
            throw new IOException("Directorio de uploads no escribible: " + uploadPath);
        }
        
        // Nombre único sin path traversal (solo el basename del original)
        String original = file.getOriginalFilename();
        String safeOriginal = "foto";
        if (original != null && !original.isBlank()) {
            String base = Paths.get(original).getFileName().toString().replaceAll("[\\\\/]+", "_");
            if (!base.isBlank()) {
                safeOriginal = base;
            }
        }
        String fileName = UUID.randomUUID() + "_" + safeOriginal;
        Path filePath = uploadPath.resolve(fileName).normalize();
        if (!filePath.startsWith(uploadPath)) {
            throw new IOException("Nombre de archivo no válido");
        }
        
        String fotoAnterior = concursante.getFoto();

        // Guardar el archivo
        Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);
        
        // Actualizar solo el nombre del archivo en el concursante
        concursante.setFoto(fileName);
        concursanteRepository.save(concursante);

        Map<String, Object> camposPrevios = new HashMap<>();
        camposPrevios.put("foto", fotoAnterior);
        undoService.registrar("cambiar_foto_concursante",
                "Cambiar foto del concursante " + concursanteId,
                Collections.singletonList(UndoService.accionActualizarCampos("concursantes", concursanteId, camposPrevios)));
        
        return fileName;
    }

    private BigDecimal extraerNumerosDelTexto(String texto) {
        if (texto == null || texto.trim().isEmpty()) {
            return BigDecimal.ZERO;
        }
        
        BigDecimal total = BigDecimal.ZERO;
        
        // Buscar patrones de números incluyendo decimales con punto o coma
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("\\d+(?:[.,]\\d+)?");
        java.util.regex.Matcher matcher = pattern.matcher(texto);
        
        while (matcher.find()) {
            try {
                String numeroStr = matcher.group().replace(',', '.');
                BigDecimal numero = new BigDecimal(numeroStr);
                total = total.add(numero);
            } catch (NumberFormatException e) {
                // Ignorar números mal formateados
                continue;
            }
        }
        
        return total;
    }
} 