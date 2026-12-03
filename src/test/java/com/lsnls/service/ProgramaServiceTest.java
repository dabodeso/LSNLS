package com.lsnls.service;

import com.lsnls.dto.ConcursanteDTO;
import com.lsnls.dto.ProgramaDTO;
import com.lsnls.entity.Concursante;
import com.lsnls.entity.Programa;
import com.lsnls.repository.ConcursanteRepository;
import com.lsnls.repository.ProgramaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import javax.persistence.EntityManager;
import javax.persistence.Query;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProgramaServiceTest {

    @Mock
    private ProgramaRepository programaRepository;
    @Mock
    private ConfiguracionGlobalService configuracionService;
    @Mock
    private EntityManager entityManager;
    @Mock
    private UndoService undoService;
    @Mock
    private ConcursanteRepository concursanteRepository;
    @Mock
    private ConcursanteService concursanteService;
    @Mock
    private AuthorizationService authorizationService;

    @InjectMocks
    private ProgramaService service;

    private Programa programa;

    @BeforeEach
    void setUp() {
        programa = new Programa();
        programa.setId(1L);
        programa.setCodigo("P01");
        programa.setTemporada(1);
        programa.setEstado(Programa.EstadoPrograma.borrador);
        programa.setDuracionObjetivo("45m");
    }

    private void mockConcursantesCount(long count) {
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getSingleResult()).thenReturn(count);
    }

    private void stubSaveConId() {
        when(programaRepository.save(any(Programa.class))).thenAnswer(inv -> {
            Programa p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(1L);
            }
            return p;
        });
    }

    @Test
    void findAllYFindById() {
        when(programaRepository.findAll()).thenReturn(Collections.singletonList(programa));
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        when(programaRepository.findById(9L)).thenReturn(Optional.empty());

        assertEquals(1, service.findAll().size());
        assertTrue(service.findById(1L).isPresent());
        assertTrue(service.findById(9L).isEmpty());
        assertEquals(1, service.findAllDTO().size());
        assertTrue(service.findByIdDTO(1L).isPresent());
        assertEquals("P01", service.findByIdDTO(1L).get().getCodigo());
    }

    @Test
    void findAllPaginated() {
        // Sin Sort → fechaEmision DESC en memoria (nulls first)
        when(programaRepository.findAll()).thenReturn(Collections.singletonList(programa));

        Map<String, Object> response = service.findAllPaginated(PageRequest.of(0, 10));
        assertEquals(1, ((List<?>) response.get("programas")).size());
        assertEquals(0, response.get("currentPage"));
        assertEquals(1L, response.get("totalItems"));
        assertEquals(1, response.get("totalPages"));
    }

    @Test
    void findAllPaginated_porFechaEmision_nullsFirstLuegoDesc() {
        Programa sinFecha = new Programa();
        sinFecha.setId(3L);
        sinFecha.setCodigo("3");
        sinFecha.setTemporada(1);
        sinFecha.setFechaEmision(null);
        Programa reciente = new Programa();
        reciente.setId(2L);
        reciente.setCodigo("2");
        reciente.setTemporada(1);
        reciente.setFechaEmision(java.time.LocalDate.of(2026, 11, 20));
        Programa antiguo = new Programa();
        antiguo.setId(1L);
        antiguo.setCodigo("1");
        antiguo.setTemporada(1);
        antiguo.setFechaEmision(java.time.LocalDate.of(2026, 1, 10));
        when(programaRepository.findAll()).thenReturn(Arrays.asList(antiguo, reciente, sinFecha));

        Map<String, Object> response = service.findAllPaginated(
                PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("fechaEmision").descending()));
        @SuppressWarnings("unchecked")
        List<ProgramaDTO> programas = (List<ProgramaDTO>) response.get("programas");
        assertEquals(Arrays.asList(3L, 2L, 1L),
                programas.stream().map(ProgramaDTO::getId).collect(java.util.stream.Collectors.toList()));
    }

    @Test
    void findAllPaginated_porCodigoNumerico_ordenaNatural() {
        Programa p10 = new Programa();
        p10.setId(10L);
        p10.setCodigo("10");
        p10.setTemporada(1);
        Programa p2 = new Programa();
        p2.setId(2L);
        p2.setCodigo("2");
        p2.setTemporada(1);
        Programa p463 = new Programa();
        p463.setId(463L);
        p463.setCodigo("463");
        p463.setTemporada(7);
        when(programaRepository.findAll()).thenReturn(Arrays.asList(p10, p463, p2));

        Map<String, Object> response = service.findAllPaginated(
                PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("codigo").ascending()));
        @SuppressWarnings("unchecked")
        List<ProgramaDTO> programas = (List<ProgramaDTO>) response.get("programas");
        assertEquals(Arrays.asList("2", "10", "463"),
                programas.stream().map(ProgramaDTO::getCodigo).collect(java.util.stream.Collectors.toList()));
    }

    @Test
    void findAllPaginated_porId_usaPageableJpa() {
        Page<Programa> page = new PageImpl<>(Collections.singletonList(programa), PageRequest.of(0, 10), 1);
        when(programaRepository.findAll(any(org.springframework.data.domain.Pageable.class))).thenReturn(page);

        Map<String, Object> response = service.findAllPaginated(
                PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("id").descending()));
        assertEquals(1, ((List<?>) response.get("programas")).size());
        verify(programaRepository).findAll(any(org.springframework.data.domain.Pageable.class));
    }

    @Test
    void create_asignaDuracionYCodigoPorDefecto() {
        when(configuracionService.getDuracionObjetivo()).thenReturn("45m");
        stubSaveConId();
        when(programaRepository.findAllCodigos()).thenReturn(List.of("100", "446", "APLAZADO", "447x", " 12 "));
        Programa nuevo = new Programa();
        nuevo.setTemporada(2);
        nuevo.setDuracionObjetivo(null);

        Programa saved = service.create(nuevo);
        assertEquals("45m", saved.getDuracionObjetivo());
        assertEquals("447", saved.getCodigo());
        assertEquals(1L, saved.getId());
        assertEquals(Programa.EstadoPrograma.borrador, saved.getEstado());
    }

    @Test
    void create_sinCodigosNumericos_empiezaEnUno() {
        when(programaRepository.save(any(Programa.class))).thenAnswer(inv -> {
            Programa p = inv.getArgument(0);
            p.setId(99L);
            return p;
        });
        when(programaRepository.findAllCodigos()).thenReturn(Arrays.asList("APLAZADO", "REPE", " ", null));

        Programa saved = service.create(new Programa());
        assertEquals("1", saved.getCodigo());
        assertEquals(99L, saved.getId());
    }

    @Test
    void create_respetaCodigoManualAunqueNoSeaNumerico() {
        stubSaveConId();
        Programa nuevo = new Programa();
        nuevo.setCodigo("APLAZADO");
        nuevo.setDuracionObjetivo("1h");
        when(programaRepository.findByCodigo("APLAZADO")).thenReturn(Optional.empty());

        Programa saved = service.create(nuevo);
        assertEquals("APLAZADO", saved.getCodigo());
        verify(programaRepository, never()).findAllCodigos();
    }

    @Test
    void createFromDTO_sinCodigo_asignaSiguiente() {
        when(configuracionService.getDuracionObjetivo()).thenReturn("45m");
        stubSaveConId();
        when(programaRepository.findAllCodigos()).thenReturn(List.of("446"));
        ProgramaDTO dto = new ProgramaDTO();
        dto.setCodigo("  ");
        dto.setTemporada(3);

        ProgramaDTO saved = service.createFromDTO(dto);
        assertEquals("447", saved.getCodigo());
    }

    @Test
    void siguienteCodigoSugerido_ignoraTextos() {
        when(programaRepository.findAllCodigos()).thenReturn(List.of("446", "APLAZADO"));
        assertEquals("447", service.siguienteCodigoSugerido());
    }

    @Test
    void create_codigoDuplicado() {
        Programa nuevo = new Programa();
        nuevo.setCodigo("P01");
        when(programaRepository.findByCodigo("P01")).thenReturn(Optional.of(programa));
        assertThrows(IllegalArgumentException.class, () -> service.create(nuevo));
    }

    @Test
    void create_conservaDuracionSiYaTiene() {
        stubSaveConId();
        Programa nuevo = new Programa();
        nuevo.setCodigo("PX");
        nuevo.setDuracionObjetivo("1h");
        when(programaRepository.findByCodigo("PX")).thenReturn(Optional.empty());

        Programa saved = service.create(nuevo);
        assertEquals("1h", saved.getDuracionObjetivo());
        assertEquals("PX", saved.getCodigo());
    }

    @Test
    void createFromDTO() {
        when(configuracionService.getDuracionObjetivo()).thenReturn("45m");
        stubSaveConId();
        ProgramaDTO dto = new ProgramaDTO();
        dto.setCodigo("D1");
        dto.setTemporada(3);
        dto.setEstado("borrador");
        dto.setTotalPremios(new BigDecimal("10"));
        when(programaRepository.findByCodigo("D1")).thenReturn(Optional.empty());

        ProgramaDTO saved = service.createFromDTO(dto);
        assertNotNull(saved.getId());
        assertEquals("D1", saved.getCodigo());
        assertEquals("borrador", saved.getEstado());
    }

    @Test
    void createFromDTO_estadoInvalido_usaBorrador() {
        when(configuracionService.getDuracionObjetivo()).thenReturn("45m");
        stubSaveConId();
        ProgramaDTO dto = new ProgramaDTO();
        dto.setCodigo("D2");
        dto.setEstado("no_existe");
        when(programaRepository.findByCodigo("D2")).thenReturn(Optional.empty());

        ProgramaDTO saved = service.createFromDTO(dto);
        assertEquals("borrador", saved.getEstado());
    }

    @Test
    void updateYUpdateFromDTO() {
        stubSaveConId();
        Programa updated = service.update(1L, programa);
        assertEquals(1L, updated.getId());

        ProgramaDTO dto = new ProgramaDTO();
        dto.setCodigo("P99");
        dto.setTemporada(1);
        dto.setEstado("grabado");
        when(programaRepository.existsByCodigoAndIdNot("P99", 1L)).thenReturn(false);
        ProgramaDTO dtoSaved = service.updateFromDTO(1L, dto);
        assertEquals("P99", dtoSaved.getCodigo());
        assertEquals("grabado", dtoSaved.getEstado());
    }

    @Test
    void updateFromDTO_codigoObligatorioYDuplicadoYLargo() {
        ProgramaDTO sinCodigo = new ProgramaDTO();
        assertThrows(IllegalArgumentException.class, () -> service.updateFromDTO(1L, sinCodigo));

        ProgramaDTO largo = new ProgramaDTO();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 33; i++) {
            sb.append("A");
        }
        largo.setCodigo(sb.toString());
        assertThrows(IllegalArgumentException.class, () -> service.updateFromDTO(1L, largo));

        ProgramaDTO dup = new ProgramaDTO();
        dup.setCodigo("P01");
        when(programaRepository.existsByCodigoAndIdNot("P01", 1L)).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.updateFromDTO(1L, dup));
    }

    @Test
    void updateCampo_variosKeys() {
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        stubSaveConId();
        when(programaRepository.existsByCodigoAndIdNot("NEW", 1L)).thenReturn(false);

        Map<String, Object> campos = new HashMap<>();
        campos.put("codigo", "NEW");
        campos.put("temporada", "4");
        campos.put("totalPremios", "12.50");
        campos.put("creditosEspeciales", "cred");
        campos.put("notas", "nota");
        campos.put("resultadoAcumulado", "3.2");
        campos.put("duracionAcumulada", "01:02:03");
        campos.put("fechaEmision", "2024-05-01");
        campos.put("desconocido", "x");

        ProgramaDTO dto = service.updateCampo(1L, campos);
        assertEquals("NEW", dto.getCodigo());
        assertEquals(4, dto.getTemporada());
        assertEquals(new BigDecimal("12.50"), dto.getTotalPremios());
        assertEquals("cred", dto.getCreditosEspeciales());
        assertEquals("nota", dto.getNotas());
        assertEquals(new BigDecimal("3.2"), dto.getResultadoAcumulado());
        assertEquals(LocalTime.parse("01:02:03"), dto.getDuracionAcumulada());
        assertEquals(LocalDate.parse("2024-05-01"), dto.getFechaEmision());
        // fecha/duracion/resultado no cambian el estado; solo updateCampo({estado})
        assertEquals("borrador", dto.getEstado());
    }

    @Test
    void create_conFechaEmisionConservaEstadoManualOBorrador() {
        stubSaveConId();
        Programa nuevo = new Programa();
        nuevo.setCodigo("F1");
        nuevo.setDuracionObjetivo("45m");
        nuevo.setFechaEmision(LocalDate.of(2024, 6, 1));
        nuevo.setEstado(Programa.EstadoPrograma.grabado);
        when(programaRepository.findByCodigo("F1")).thenReturn(Optional.empty());

        Programa saved = service.create(nuevo);
        assertEquals("grabado", saved.getEstado().name());
        assertEquals(LocalDate.of(2024, 6, 1), saved.getFechaEmision());
    }

    @Test
    void updateCampo_estadoExplicitoYParseosInvalidosYNulls() {
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        stubSaveConId();

        Map<String, Object> campos = new HashMap<>();
        campos.put("temporada", null);
        campos.put("totalPremios", null);
        campos.put("resultadoAcumulado", null);
        campos.put("duracionAcumulada", "no-es-hora");
        campos.put("fechaEmision", "fecha-mala");
        campos.put("estado", "emitido");

        ProgramaDTO dto = service.updateCampo(1L, campos);
        assertNull(dto.getDuracionAcumulada());
        assertNull(dto.getFechaEmision());
        assertEquals("emitido", dto.getEstado());
    }

    @Test
    void updateCampo_estadoInvalidoYVacios() {
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        stubSaveConId();

        Map<String, Object> campos = new HashMap<>();
        campos.put("duracionAcumulada", "");
        campos.put("fechaEmision", "");
        campos.put("estado", "");
        campos.put("estadoInvalido", "x");
        campos.put("estado", "NOPE");

        ProgramaDTO dto = service.updateCampo(1L, campos);
        assertNull(dto.getDuracionAcumulada());
        assertNull(dto.getFechaEmision());
    }

    @Test
    void updateCampo_noEncontrado() {
        when(programaRepository.findById(5L)).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class, () -> service.updateCampo(5L, new HashMap<>()));
    }

    @Test
    void delete_noEncontrado() {
        when(programaRepository.findById(1L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.delete(1L));
    }

    @Test
    void delete_conConcursantes() {
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        mockConcursantesCount(3L);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.delete(1L));
        assertTrue(ex.getMessage().contains("concursante"));
        verify(programaRepository, never()).deleteById(1L);
    }

    @Test
    void delete_programado() {
        programa.setEstado(Programa.EstadoPrograma.programado);
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        mockConcursantesCount(0L);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.delete(1L));
        assertTrue(ex.getMessage().contains("programado"));
    }

    @Test
    void delete_emitido() {
        programa.setEstado(Programa.EstadoPrograma.emitido);
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        when(authorizationService.isAdmin()).thenReturn(false);
        mockConcursantesCount(0L);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.delete(1L));
        assertTrue(ex.getMessage().contains("emitido"));
    }

    @Test
    void delete_emitidoLoPermiteAdmin() {
        programa.setEstado(Programa.EstadoPrograma.emitido);
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        when(authorizationService.isAdmin()).thenReturn(true);
        mockConcursantesCount(0L);

        service.delete(1L);

        verify(programaRepository).deleteById(1L);
    }

    @Test
    void delete_okConUndo() {
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        mockConcursantesCount(0L);
        Map<String, Object> snapshot = new HashMap<>();
        snapshot.put("id", 1L);
        when(undoService.snapshotFila("programas", 1L)).thenReturn(snapshot);

        service.delete(1L);

        verify(programaRepository).deleteById(1L);
        verify(undoService).registrar(eq("eliminar_programa"), anyString(), anyList());
    }

    @Test
    void delete_okSinSnapshot() {
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        mockConcursantesCount(0L);
        when(undoService.snapshotFila("programas", 1L)).thenReturn(null);

        service.delete(1L);

        verify(programaRepository).deleteById(1L);
        verify(undoService, never()).registrar(anyString(), anyString(), anyList());
    }

    @Test
    void getDuracionObjetivoYUpdate() {
        when(configuracionService.getDuracionObjetivo()).thenReturn("45m");
        assertEquals("45m", service.getDuracionObjetivo());

        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        service.updateDuracionObjetivo(1L, "1h");
        verify(programaRepository).save(programa);
        assertEquals("1h", programa.getDuracionObjetivo());

        when(programaRepository.findById(8L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.updateDuracionObjetivo(8L, "1h"));
    }

    @Test
    void updateCampo_programaEmitidoSoloPermiteEstado() {
        programa.setEstado(Programa.EstadoPrograma.emitido);
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        Map<String, Object> campos = new HashMap<>();
        campos.put("notas", "x");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> service.updateCampo(1L, campos));
        assertTrue(ex.getMessage().contains("emitido"));
    }

    @Test
    void updateCampo_emitidoLoCorrigeAdmin() {
        programa.setEstado(Programa.EstadoPrograma.emitido);
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        when(authorizationService.isAdmin()).thenReturn(true);
        stubSaveConId();

        ProgramaDTO dto = service.updateCampo(1L, Map.of("notas", "corregido"));

        assertEquals("corregido", dto.getNotas());
    }

    @Test
    void updateCampo_pasaAEmitidoActualizaConcursantes() {
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        stubSaveConId();
        Concursante c = new Concursante();
        c.setId(9L);
        c.setEstado("programado");
        when(concursanteRepository.findByNumeroPrograma(1)).thenReturn(Collections.singletonList(c));
        when(concursanteRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        Map<String, Object> campos = new HashMap<>();
        campos.put("estado", "emitido");
        ProgramaDTO dto = service.updateCampo(1L, campos);

        assertEquals("emitido", dto.getEstado());
        assertEquals("emitido", c.getEstado());
        verify(concursanteRepository).saveAll(anyList());
    }

    @Test
    void updateCampo_saleDeEmitidoPasaConcursantesAProgramado() {
        programa.setEstado(Programa.EstadoPrograma.emitido);
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        stubSaveConId();
        Concursante c = new Concursante();
        c.setId(9L);
        c.setEstado("emitido");
        when(concursanteRepository.findByNumeroPrograma(1)).thenReturn(Collections.singletonList(c));
        when(concursanteRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        Map<String, Object> campos = new HashMap<>();
        campos.put("estado", "borrador");
        ProgramaDTO dto = service.updateCampo(1L, campos);

        assertEquals("borrador", dto.getEstado());
        assertEquals("programado", c.getEstado());
    }

    @Test
    void updateCampo_programaEmitidoPermiteCambiarSoloEstado() {
        programa.setEstado(Programa.EstadoPrograma.emitido);
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        stubSaveConId();
        when(concursanteRepository.findByNumeroPrograma(1)).thenReturn(Collections.emptyList());

        Map<String, Object> campos = new HashMap<>();
        campos.put("estado", "borrador");
        ProgramaDTO dto = service.updateCampo(1L, campos);

        assertEquals("borrador", dto.getEstado());
    }

    @Test
    void updateCampo_editadoRechazaConcursantesNoEditados() {
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        ConcursanteDTO grabado = new ConcursanteDTO();
        grabado.setNumeroConcursante(15);
        grabado.setEstado("grabado");
        ConcursanteDTO emitido = new ConcursanteDTO();
        emitido.setNumeroConcursante(22);
        emitido.setEstado("emitido");
        ConcursanteDTO editado = new ConcursanteDTO();
        editado.setNumeroConcursante(8);
        editado.setEstado("editado");
        when(concursanteService.findByProgramaId(1L)).thenReturn(Arrays.asList(emitido, grabado, editado));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> service.updateCampo(1L, Map.of("estado", "editado")));

        assertTrue(ex.getMessage().contains("15"));
        assertTrue(ex.getMessage().contains("22"));
        assertEquals("No se puede pasar el programa a editado: los concursantes 15, 22 no están editados.",
            ex.getMessage());
        assertEquals(Programa.EstadoPrograma.borrador, programa.getEstado());
        verify(programaRepository, never()).save(any());
    }

    @Test
    void updateCampo_editadoPermiteSiTodosEstanEditados() {
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));
        stubSaveConId();
        ConcursanteDTO editado = new ConcursanteDTO();
        editado.setNumeroConcursante(8);
        editado.setEstado("EDITADO");
        when(concursanteService.findByProgramaId(1L)).thenReturn(Collections.singletonList(editado));

        ProgramaDTO dto = service.updateCampo(1L, Map.of("estado", "editado"));

        assertEquals("editado", dto.getEstado());
    }

    @Test
    void updateDuracionObjetivo_programaEmitidoFalla() {
        programa.setEstado(Programa.EstadoPrograma.emitido);
        when(programaRepository.findById(1L)).thenReturn(Optional.of(programa));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> service.updateDuracionObjetivo(1L, "1h"));
        assertTrue(ex.getMessage().contains("emitido"));
        verify(programaRepository, never()).save(programa);
    }
}
