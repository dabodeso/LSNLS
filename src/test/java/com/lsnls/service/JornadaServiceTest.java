package com.lsnls.service;

import com.lsnls.dto.JornadaDTO;
import com.lsnls.dto.ReciclajeComboDTO;
import com.lsnls.entity.Combo;
import com.lsnls.entity.Concursante;
import com.lsnls.entity.Cuestionario;
import com.lsnls.entity.Jornada;
import com.lsnls.entity.JornadaCuestionarioAsignacion;
import com.lsnls.entity.Pregunta;
import com.lsnls.entity.PreguntaCombo;
import com.lsnls.entity.Usuario;
import com.lsnls.repository.ComboRepository;
import com.lsnls.repository.ConcursanteRepository;
import com.lsnls.repository.CuestionarioRepository;
import com.lsnls.repository.JornadaRepository;
import com.lsnls.repository.PreguntaComboRepository;
import com.lsnls.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import javax.persistence.EntityManager;
import javax.persistence.Query;
import javax.persistence.TypedQuery;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JornadaServiceTest {

    @Mock private JornadaRepository jornadaRepository;
    @Mock private CuestionarioRepository cuestionarioRepository;
    @Mock private ComboRepository comboRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ExcelExportService excelExportService;
    @Mock private CuestionarioService cuestionarioService;
    @Mock private ComboService comboService;
    @Mock private PreguntaComboRepository preguntaComboRepository;
    @Mock private EntityManager entityManager;
    @Mock private UndoService undoService;
    @Mock private ConcursanteRepository concursanteRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private PreguntaService preguntaService;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private TypedQuery<Object> typedQuery;
    @Mock private Query nativeQuery;

    @InjectMocks
    private JornadaService jornadaService;

    private final String[] estadoPersistidoParaTest = { null };

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        estadoPersistidoParaTest[0] = null;
        when(entityManager.createQuery(anyString(), any(Class.class))).thenReturn((TypedQuery) typedQuery);
        when(entityManager.createQuery(anyString())).thenReturn(typedQuery);
        when(typedQuery.setParameter(anyString(), nullable(Object.class))).thenReturn(typedQuery);
        when(typedQuery.setParameter(anyInt(), nullable(Object.class))).thenReturn(typedQuery);
        when(typedQuery.setMaxResults(anyInt())).thenReturn(typedQuery);
        when(typedQuery.getSingleResult()).thenReturn(0L);
        when(typedQuery.getResultList()).thenReturn(Collections.emptyList());

        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            if (sql != null && sql.contains("SELECT estado FROM jornadas")) {
                Query estadoQuery = org.mockito.Mockito.mock(Query.class);
                when(estadoQuery.setParameter(anyInt(), nullable(Object.class))).thenReturn(estadoQuery);
                when(estadoQuery.setParameter(anyString(), nullable(Object.class))).thenReturn(estadoQuery);
                when(estadoQuery.getSingleResult()).thenAnswer(a -> {
                    // El último save deja el estado esperado en la jornada mockeada
                    return estadoPersistidoParaTest[0] != null ? estadoPersistidoParaTest[0] : "preparacion";
                });
                return estadoQuery;
            }
            return nativeQuery;
        });
        when(nativeQuery.setParameter(anyString(), nullable(Object.class))).thenReturn(nativeQuery);
        when(nativeQuery.setParameter(anyInt(), nullable(Object.class))).thenReturn(nativeQuery);
        when(nativeQuery.getSingleResult()).thenReturn(0L);
        when(nativeQuery.getResultList()).thenReturn(Collections.emptyList());
        when(nativeQuery.executeUpdate()).thenReturn(1);
        when(jdbcTemplate.queryForObject(anyString(), eq(Number.class), any(), any())).thenReturn(0L);
        when(jdbcTemplate.execute(any(ConnectionCallback.class))).thenReturn(null);
        when(entityManager.getFlushMode()).thenReturn(javax.persistence.FlushModeType.AUTO);

        when(undoService.snapshotFila(anyString(), any())).thenReturn(Collections.singletonMap("id", 1L));
        when(undoService.snapshotFilas(anyString(), anyString(), any())).thenReturn(Collections.emptyList());
        when(jornadaRepository.save(any(Jornada.class))).thenAnswer(inv -> {
            Jornada j = inv.getArgument(0);
            if (j.getId() == null) {
                j.setId(1L);
            }
            if (j.getEstado() != null) {
                estadoPersistidoParaTest[0] = j.getEstado().name();
            }
            return j;
        });
    }

    private Usuario usuarioMinimo() {
        Usuario u = new Usuario();
        u.setId(10L);
        u.setNombre("admin");
        u.setRol(Usuario.RolUsuario.ROLE_ADMIN);
        return u;
    }

    private void stubAlrededor(Jornada... jornadas) {
        Map<Long, Jornada> porId = new HashMap<>();
        List<JornadaRepository.JornadaFechaVista> vistas = new java.util.ArrayList<>();
        for (Jornada jornada : jornadas) {
            porId.put(jornada.getId(), jornada);
            final Long id = jornada.getId();
            final LocalDate fecha = jornada.getFechaJornada();
            vistas.add(new JornadaRepository.JornadaFechaVista() {
                @Override public Long getId() { return id; }
                @Override public LocalDate getFechaJornada() { return fecha; }
            });
        }
        when(jornadaRepository.findIdYFecha()).thenReturn(vistas);
        when(jornadaRepository.findAllById(any())).thenAnswer(inv -> {
            Iterable<?> ids = inv.getArgument(0);
            List<Jornada> encontradas = new java.util.ArrayList<>();
            for (Object id : ids) {
                Jornada jornada = porId.get(((Number) id).longValue());
                if (jornada != null) {
                    encontradas.add(jornada);
                }
            }
            return encontradas;
        });
    }

    private void ponerCuestionarioLibre(Jornada jornada, long id) {
        Cuestionario cuestionario = new Cuestionario();
        cuestionario.setId(id);
        cuestionario.setEstado(Cuestionario.EstadoCuestionario.aprobado);
        cuestionario.setTematica("TEMA");
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(cuestionario, null, null, null, null, null));
    }

    private Jornada jornadaBase() {
        Jornada j = new Jornada();
        j.setId(1L);
        j.setNombre("Jornada 1");
        j.setLugar("Madrid");
        j.setFechaJornada(LocalDate.of(2026, 1, 15));
        j.setEstado(Jornada.EstadoJornada.preparacion);
        j.setCreacionUsuario(usuarioMinimo());
        j.setNotas("notas");
        return j;
    }

    private JornadaDTO dtoMinimo() {
        JornadaDTO dto = new JornadaDTO();
        dto.setNombre("Jornada nueva");
        dto.setLugar("Sevilla");
        dto.setFechaJornada(LocalDate.of(2026, 3, 1));
        dto.setNotas("ok");
        return dto;
    }

    @Test
    void obtenerTodas_devuelveDtos() {
        when(jornadaRepository.findAllOrderByFechaCreacionDesc()).thenReturn(Collections.singletonList(jornadaBase()));

        List<JornadaDTO> result = jornadaService.obtenerTodas();

        assertEquals(1, result.size());
        assertEquals("Jornada 1", result.get(0).getNombre());
        assertEquals("preparacion", result.get(0).getEstado());
        assertEquals(10L, result.get(0).getCreacionUsuarioId());
    }

    @Test
    void listarNoReescribeEstadosLegacy() {
        when(jornadaRepository.findAllOrderByFechaCreacionDesc()).thenReturn(Collections.singletonList(jornadaBase()));

        jornadaService.obtenerTodas();

        verify(entityManager, never()).createNativeQuery(contains("UPDATE jornadas SET estado"));
    }

    @Test
    void alArrancarNormalizaEstadosLegacy() {
        jornadaService.normalizarEstadosLegacyAlArrancar();

        verify(entityManager).createNativeQuery("UPDATE jornadas SET estado='preparacion' WHERE estado='borrador'");
        verify(entityManager).createNativeQuery("UPDATE jornadas SET estado='completada' WHERE estado='completa'");
        verify(entityManager).createNativeQuery("UPDATE jornadas SET estado='archivada' WHERE estado='grabada'");
        verify(nativeQuery, times(3)).executeUpdate();
    }

    @Test
    void listadoAgrupaReutilizadoYAsignadoSinMirarLasPreguntas() {
        Jornada jornada = jornadaBase();
        Cuestionario cuestionario = new Cuestionario();
        cuestionario.setId(5L);
        cuestionario.setEstado(Cuestionario.EstadoCuestionario.aprobado);
        cuestionario.setTematica("Historia");
        Combo combo = comboConFactores(11L, "X2", "X10", "X3");
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(cuestionario, null, null, null, null, null));
        jornada.reemplazarCombosPorSlot(Arrays.asList(combo, null, null, null, null, null));
        when(jornadaRepository.findAllOrderByFechaCreacionDesc()).thenReturn(Collections.singletonList(jornada));
        when(nativeQuery.getResultList()).thenReturn(
            Collections.singletonList(new Object[]{1L, 5L}),
            Collections.emptyList(),
            Collections.singletonList(new Object[]{5L, 42}),
            Collections.emptyList(),
            Arrays.asList(
                new Object[]{11L, "X2"},
                new Object[]{11L, "X10"},
                new Object[]{11L, "X3"}));

        List<JornadaDTO> result = jornadaService.obtenerTodas();

        JornadaDTO.CuestionarioResumenDTO resumenCuestionario = result.get(0).getCuestionarios().get(0);
        JornadaDTO.ComboResumenDTO resumenCombo = result.get(0).getCombos().get(0);
        assertEquals("Historia", resumenCuestionario.getTematica());
        assertTrue(resumenCuestionario.isReutilizado());
        assertTrue(resumenCuestionario.isAsignadoAConcursante());
        assertEquals(Integer.valueOf(42), resumenCuestionario.getNumeroConcursante());
        assertNull(resumenCuestionario.getTotalPreguntas());
        assertEquals(11L, resumenCombo.getId());
        assertEquals("X10", resumenCombo.getMultiplicadorMaximo());
        assertNull(resumenCombo.getTotalPreguntas());
        verify(concursanteRepository, never()).existsByCuestionario_Id(any());
        verify(concursanteRepository, never()).existsByCombo_Id(any());
        verify(entityManager, never()).createNativeQuery(contains("SELECT COUNT(*) FROM historial_jornadas"));
        verify(entityManager).createNativeQuery(contains("FROM combos_preguntas"));
        verify(entityManager, times(2)).createNativeQuery(contains("numero_concursante FROM concursantes"));
    }

    @Test
    void obtenerPorId_empty() {
        when(jornadaRepository.findById(99L)).thenReturn(Optional.empty());
        assertFalse(jornadaService.obtenerPorId(99L).isPresent());
    }

    @Test
    void obtenerPorId_present() {
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornadaBase()));
        Optional<JornadaDTO> result = jornadaService.obtenerPorId(1L);
        assertTrue(result.isPresent());
        assertEquals(1L, result.get().getId());
        assertEquals("admin", result.get().getCreacionUsuarioNombre());
    }

    @Test
    void crear_usuarioNoExiste() {
        when(jornadaRepository.existsByNombre("Jornada nueva")).thenReturn(false);
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.crear(dtoMinimo(), 99L));
        assertTrue(ex.getMessage().contains("Usuario no encontrado"));
    }

    @Test
    void crear_nombreDuplicado() {
        when(jornadaRepository.existsByNombre("Jornada nueva")).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> jornadaService.crear(dtoMinimo(), 10L));
    }

    @Test
    void crear_okMinimo() {
        when(jornadaRepository.existsByNombre("Jornada nueva")).thenReturn(false);
        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(usuarioMinimo()));

        JornadaDTO result = jornadaService.crear(dtoMinimo(), 10L);

        assertNotNull(result.getId());
        assertEquals("Jornada nueva", result.getNombre());
        assertEquals("preparacion", result.getEstado());
        assertEquals(10L, result.getCreacionUsuarioId());
        verify(jornadaRepository).save(any(Jornada.class));
    }

    @Test
    void crear_demasiadosCuestionarios() {
        JornadaDTO dto = dtoMinimo();
        dto.setCuestionarioIds(Arrays.asList(1L, 2L, 3L, 4L, 5L, 6L, 7L));
        when(jornadaRepository.existsByNombre(anyString())).thenReturn(false);
        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(usuarioMinimo()));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.crear(dto, 10L));
        assertTrue(ex.getMessage().contains("Máximo 6"));
    }

    @Test
    void actualizar_noEncontrada() {
        when(jornadaRepository.findById(1L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> jornadaService.actualizar(1L, dtoMinimo()));
    }

    @Test
    void actualizar_completadaNoEditable() {
        Jornada j = jornadaBase();
        j.setEstado(Jornada.EstadoJornada.completada);
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));
        assertThrows(IllegalArgumentException.class, () -> jornadaService.actualizar(1L, dtoMinimo()));
    }

    @Test
    void actualizar_completadaLaCorrigeAdmin() {
        Jornada j = jornadaBase();
        j.setEstado(Jornada.EstadoJornada.completada);
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));
        when(authorizationService.isAdmin()).thenReturn(true);
        JornadaDTO dto = dtoMinimo();
        dto.setNombre("Corregida");

        JornadaDTO result = jornadaService.actualizar(1L, dto);

        assertEquals("Corregida", result.getNombre());
        verify(jornadaRepository).save(any(Jornada.class));
    }

    @Test
    void actualizar_archivadaLaCorrigeAdmin() {
        Jornada j = jornadaBase();
        j.setEstado(Jornada.EstadoJornada.archivada);
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));
        when(authorizationService.isAdmin()).thenReturn(true);
        JornadaDTO dto = dtoMinimo();
        dto.setNombre("Archivada corregida");

        JornadaDTO result = jornadaService.actualizar(1L, dto);

        assertEquals("Archivada corregida", result.getNombre());
        verify(jornadaRepository).save(any(Jornada.class));
    }

    @Test
    void eliminar_archivadaLaPermiteAdmin() {
        Jornada j = jornadaBase();
        j.setEstado(Jornada.EstadoJornada.archivada);
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));
        when(authorizationService.isAdmin()).thenReturn(true);

        jornadaService.eliminar(1L);

        verify(jornadaRepository).delete(j);
    }

    @Test
    void actualizar_ok() {
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornadaBase()));
        JornadaDTO dto = dtoMinimo();
        dto.setNombre("Jornada editada");

        JornadaDTO result = jornadaService.actualizar(1L, dto);

        assertEquals("Jornada editada", result.getNombre());
        assertEquals("Sevilla", result.getLugar());
        verify(jornadaRepository).save(any(Jornada.class));
    }

    @Test
    void actualizar_asignarComboNoRecreaAsignacionesDeCuestionario() {
        Jornada jornada = jornadaBase();
        Cuestionario cuestionario = cuestionarioAdjudicado(2L);
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(cuestionario, null, null, null, null, null));
        JornadaCuestionarioAsignacion asignacionOriginal = jornada.getCuestionarioAsignaciones().iterator().next();
        Combo combo = comboAdjudicado(4L);
        combo.setEstado(Combo.EstadoCombo.aprobado);
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(cuestionarioRepository.findById(2L)).thenReturn(Optional.of(cuestionario));
        when(comboRepository.findById(4L)).thenReturn(Optional.of(combo));
        when(comboService.cambiarEstadoAtomico(eq(4L),
            eq(Combo.EstadoCombo.aprobado),
            eq(Combo.EstadoCombo.adjudicado))).thenReturn(true);

        JornadaDTO dto = dtoMinimo();
        dto.setCuestionarioIds(Arrays.asList(2L, null, null, null, null, null));
        dto.setComboIds(Collections.singletonList(4L));

        jornadaService.actualizar(1L, dto);

        assertEquals(1, jornada.getCuestionarioAsignaciones().size());
        assertSame(asignacionOriginal, jornada.getCuestionarioAsignaciones().iterator().next());
        assertEquals(1, jornada.getComboAsignaciones().size());
        assertEquals(4L, jornada.getComboAsignaciones().iterator().next().getCombo().getId());
    }

    @Test
    void eliminar_noExiste() {
        when(jornadaRepository.findById(5L)).thenReturn(Optional.empty());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.eliminar(5L));
        assertTrue(ex.getMessage().contains("no encontrada"));
    }

    @Test
    void eliminar_archivadaNoPermitido() {
        Jornada j = jornadaBase();
        j.setEstado(Jornada.EstadoJornada.archivada);
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));
        assertThrows(IllegalArgumentException.class, () -> jornadaService.eliminar(1L));
    }

    @Test
    void eliminar_conConcursantesAsignados() {
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornadaBase()));
        when(typedQuery.getSingleResult()).thenReturn(3L);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.eliminar(1L));
        assertTrue(ex.getMessage().contains("concursante"));
    }

    @Test
    void eliminar_ok() {
        Jornada j = jornadaBase();
        Cuestionario c = new Cuestionario();
        c.setId(20L);
        c.setEstado(Cuestionario.EstadoCuestionario.adjudicado);
        c.setNivel(Cuestionario.NivelCuestionario._1LS);
        Combo combo = new Combo();
        combo.setId(30L);
        combo.setEstado(Combo.EstadoCombo.adjudicado);
        combo.setNivel(Combo.NivelCombo._5LS);
        j.setCuestionarios(new HashSet<>(Collections.singletonList(c)));
        j.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));

        jornadaService.eliminar(1L);

        verify(jornadaRepository).delete(j);
        verify(undoService).snapshotFila(eq("jornadas"), eq(1L));
        verify(undoService).registrar(eq("eliminar_jornada"), anyString(), any());
        assertEquals(Cuestionario.EstadoCuestionario.aprobado, c.getEstado());
        assertEquals(Combo.EstadoCombo.aprobado, combo.getEstado());
    }

    @Test
    void cambiarEstado_noEncontrada() {
        when(jornadaRepository.findById(1L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> jornadaService.cambiarEstado(1L, "lista"));
    }

    @Test
    void cambiarEstado_invalido() {
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornadaBase()));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.cambiarEstado(1L, "no_existe"));
        assertTrue(ex.getMessage().contains("Estado no válido"));
    }

    @Test
    void cambiarEstado_aListaMarcaAdjudicado() {
        Jornada j = jornadaBase();
        Cuestionario c = new Cuestionario();
        c.setId(20L);
        c.setEstado(Cuestionario.EstadoCuestionario.aprobado);
        c.setNivel(Cuestionario.NivelCuestionario.NORMAL);
        Combo combo = new Combo();
        combo.setId(30L);
        combo.setEstado(Combo.EstadoCombo.aprobado);
        combo.setNivel(Combo.NivelCombo.NORMAL);
        j.setCuestionarios(new HashSet<>(Collections.singletonList(c)));
        j.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));

        JornadaDTO result = jornadaService.cambiarEstado(1L, "lista");

        assertEquals("lista", result.getEstado());
        assertEquals(Cuestionario.EstadoCuestionario.adjudicado, c.getEstado());
        assertEquals(Combo.EstadoCombo.adjudicado, combo.getEstado());
        verify(undoService).registrar(eq("cambiar_estado_jornada"), anyString(), any());
    }

    @Test
    void cambiarEstado_aArchivadaMarcaGrabado() {
        Jornada j = jornadaBase();
        Cuestionario c = new Cuestionario();
        c.setId(20L);
        c.setEstado(Cuestionario.EstadoCuestionario.adjudicado);
        c.setNivel(Cuestionario.NivelCuestionario.NORMAL);
        Combo combo = new Combo();
        combo.setId(30L);
        combo.setEstado(Combo.EstadoCombo.adjudicado);
        combo.setNivel(Combo.NivelCombo.NORMAL);
        j.setCuestionarios(new HashSet<>(Collections.singletonList(c)));
        j.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));

        JornadaDTO result = jornadaService.cambiarEstado(1L, "archivada");

        assertEquals("archivada", result.getEstado());
        assertEquals(Cuestionario.EstadoCuestionario.grabado, c.getEstado());
        assertEquals(Combo.EstadoCombo.grabado, combo.getEstado());
    }

    @Test
    void cambiarEstado_enGrabacionSinMultiplicadorNumericoFalla() {
        Jornada j = jornadaBase();
        Combo combo = comboConFactores(30L, "X", null, "X");
        j.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.cambiarEstado(1L, "en_grabacion"));
        assertTrue(ex.getMessage().contains("número"));
        assertTrue(ex.getMessage().contains("30"));
        assertEquals(Jornada.EstadoJornada.preparacion, j.getEstado());
    }

    @Test
    void cambiarEstado_enGrabacionConUnNumeroNoBasta() {
        Jornada j = jornadaBase();
        Combo combo = comboConFactores(30L, "X2", null, "X");
        j.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.cambiarEstado(1L, "en_grabacion"));
        assertTrue(ex.getMessage().contains("número"));
        assertTrue(ex.getMessage().contains("30"));
        assertEquals(Jornada.EstadoJornada.preparacion, j.getEstado());
    }

    @Test
    void cambiarEstado_enGrabacionConXSinNumeroFalla() {
        Jornada j = jornadaBase();
        Combo combo = comboConFactores(30L, "X2", "X3", "X");
        j.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.cambiarEstado(1L, "en_grabacion"));
        assertTrue(ex.getMessage().contains("No vale solo X"));
        assertEquals(Jornada.EstadoJornada.preparacion, j.getEstado());
    }

    @Test
    void cambiarEstado_enGrabacionConMultiplicadoresOk() {
        Jornada j = jornadaBase();
        Combo combo = comboConFactores(30L, "X2", "X3", "X4");
        j.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));

        JornadaDTO result = jornadaService.cambiarEstado(1L, "en_grabacion");

        assertEquals("en_grabacion", result.getEstado());
        assertEquals("X4", result.getCombos().get(0).getMultiplicadorMaximo());
        assertEquals(Combo.EstadoCombo.adjudicado, combo.getEstado());
    }

    @Test
    void cambiarEstado_completadaSinGrabadoNiRecicladoFalla() {
        Jornada j = jornadaBase();
        Cuestionario c = new Cuestionario();
        c.setId(20L);
        c.setEstado(Cuestionario.EstadoCuestionario.adjudicado);
        c.setNivel(Cuestionario.NivelCuestionario.NORMAL);
        Combo combo = comboConFactores(30L, "X2", "X3", "X");
        combo.setEstado(Combo.EstadoCombo.adjudicado);
        j.setCuestionarios(new HashSet<>(Collections.singletonList(c)));
        j.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.cambiarEstado(1L, "completada"));
        assertTrue(ex.getMessage().contains("grabados o reciclados"));
        assertEquals(Jornada.EstadoJornada.preparacion, j.getEstado());
    }

    @Test
    void cambiarEstado_completadaConGrabadosOk() {
        Jornada j = jornadaBase();
        Cuestionario c = new Cuestionario();
        c.setId(20L);
        c.setEstado(Cuestionario.EstadoCuestionario.grabado);
        c.setNivel(Cuestionario.NivelCuestionario.NORMAL);
        Combo combo = comboConFactores(30L, "2", "3", "X");
        combo.setEstado(Combo.EstadoCombo.grabado);
        j.setCuestionarios(new HashSet<>(Collections.singletonList(c)));
        j.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));

        JornadaDTO result = jornadaService.cambiarEstado(1L, "completada");

        assertEquals("completada", result.getEstado());
        assertEquals(Cuestionario.EstadoCuestionario.grabado, c.getEstado());
        assertEquals(Combo.EstadoCombo.grabado, combo.getEstado());
        assertEquals("X", result.getCombos().get(0).getMultiplicadorMaximo());
    }

    @Test
    void cambiarEstado_completadaConComboRecicladoOk() {
        Jornada j = jornadaBase();
        Combo combo = comboConFactores(30L, "X2", "X3", "X");
        combo.setEstado(Combo.EstadoCombo.reaprovechado);
        j.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));

        JornadaDTO result = jornadaService.cambiarEstado(1L, "completada");

        assertEquals("completada", result.getEstado());
        assertEquals(Combo.EstadoCombo.reaprovechado, combo.getEstado());
    }

    @Test
    void cambiarEstado_completadaConCuestionarioRecicladoOk() {
        Jornada j = jornadaBase();
        Cuestionario c = new Cuestionario();
        c.setId(20L);
        c.setEstado(Cuestionario.EstadoCuestionario.adjudicado);
        c.setNivel(Cuestionario.NivelCuestionario.NORMAL);
        j.reemplazarCuestionariosPorSlot(Arrays.asList(c, null, null, null, null, null));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));
        when(nativeQuery.getSingleResult()).thenReturn(1L);

        JornadaDTO result = jornadaService.cambiarEstado(1L, "completada");

        assertEquals("completada", result.getEstado());
        assertEquals(Cuestionario.EstadoCuestionario.adjudicado, c.getEstado());
        assertTrue(result.getCuestionarios().get(0).isReutilizado());
    }

    @Test
    void exportarExcel_ok() throws Exception {
        Jornada j = jornadaBase();
        j.setEstado(Jornada.EstadoJornada.lista);
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));
        when(excelExportService.exportarJornada(eq(j), nullable(Map.class))).thenReturn(new byte[]{1, 2, 3});

        byte[] bytes = jornadaService.exportarExcel(1L);

        assertEquals(3, bytes.length);
        verify(excelExportService).exportarJornada(eq(j), nullable(Map.class));
        verify(concursanteRepository, never()).findByJornada_Id(any());
    }

    @Test
    void exportarExcel_enPreparacionFalla() throws Exception {
        Jornada j = jornadaBase();
        j.setEstado(Jornada.EstadoJornada.preparacion);
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.exportarExcel(1L));
        assertTrue(ex.getMessage().contains("Lista"));
        verify(excelExportService, never()).exportarJornada(any(), nullable(Map.class));
    }

    @Test
    void exportarExcel_preCompletadaHidrataNotasDireccionDesdeBbdd() throws Exception {
        Jornada j = jornadaBase();
        j.setEstado(Jornada.EstadoJornada.lista);
        Cuestionario cuestEnGrafo = new Cuestionario();
        cuestEnGrafo.setId(101L);
        cuestEnGrafo.setNotasDireccion(null); // simula grafo sin nota
        Combo comboEnGrafo = new Combo();
        comboEnGrafo.setId(201L);
        comboEnGrafo.setNotasDireccion(null);
        j.reemplazarCuestionariosPorSlot(Arrays.asList(cuestEnGrafo, null, null, null, null, null));
        j.reemplazarCombosPorSlot(Arrays.asList(comboEnGrafo, null, null, null, null, null));

        Cuestionario cuestDb = new Cuestionario();
        cuestDb.setId(101L);
        cuestDb.setNotasDireccion("Nota dirección del cuest en jornada");
        Combo comboDb = new Combo();
        comboDb.setId(201L);
        comboDb.setNotasDireccion("Nota dirección del combo en jornada");

        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));
        when(cuestionarioRepository.findById(101L)).thenReturn(Optional.of(cuestDb));
        when(comboRepository.findById(201L)).thenReturn(Optional.of(comboDb));
        when(excelExportService.exportarJornada(eq(j), nullable(Map.class))).thenReturn(new byte[]{1});

        jornadaService.exportarExcel(1L);

        assertEquals("Nota dirección del cuest en jornada", cuestEnGrafo.getNotasDireccion());
        assertEquals("Nota dirección del combo en jornada", comboEnGrafo.getNotasDireccion());
        verify(excelExportService).exportarJornada(eq(j), nullable(Map.class));
        verify(concursanteRepository, never()).findByJornada_Id(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void exportarExcel_completadaPasaPieDeConcursantes() throws Exception {
        Jornada j = jornadaBase();
        j.setEstado(Jornada.EstadoJornada.completada);
        j.setNombre("JORNADA 115");

        Cuestionario cuest = new Cuestionario();
        cuest.setId(101L);
        Combo combo = new Combo();
        combo.setId(201L);
        combo.setPreguntaUsadaId(40L);
        Pregunta usada = new Pregunta();
        usada.setId(40L);
        usada.setPregunta("Multi usada");
        usada.setRespuesta("R");
        usada.setNivel(Pregunta.NivelPregunta._5LS);
        PreguntaCombo pc = new PreguntaCombo();
        PreguntaCombo.PreguntaComboId clave = new PreguntaCombo.PreguntaComboId();
        clave.setComboId(201L);
        clave.setPreguntaId(40L);
        pc.setId(clave);
        pc.setCombo(combo);
        pc.setPregunta(usada);
        combo.setPreguntas(Collections.singleton(pc));

        Concursante c = new Concursante();
        c.setNumeroConcursante(1155);
        c.setNombre("Carlos");
        c.setEdad("34");
        c.setLugar("Madrid");
        c.setOcupacion("Médico");
        c.setRedesSociales("@carlos");
        c.setMomentosDestacados("salió nolosabelotodo en plató");
        c.setResultado(12000);
        c.setValoracionGuionista("Muy bueno");
        c.setNotasGrabacion("Notas de plató");
        c.setRecP1("200\nok");
        c.setRecP2("ok");
        c.setRecP3("200");
        c.setRecP4(null);
        c.setRecP5("fin");
        c.setCuestionario(cuest);
        c.setCombo(combo);

        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(j));
        when(concursanteRepository.findByJornada_Id(1L)).thenReturn(Collections.singletonList(c));
        when(excelExportService.exportarJornada(eq(j), any())).thenReturn(new byte[]{9});

        jornadaService.exportarExcel(1L);

        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(excelExportService).exportarJornada(eq(j), captor.capture());
        Map<String, Object> opciones = captor.getValue();
        Map<Long, ExcelExportService.DatosPieBloque> pieCuest =
                (Map<Long, ExcelExportService.DatosPieBloque>) opciones.get(ExcelExportService.OPCION_PIE_CUESTIONARIO);
        assertEquals(1, pieCuest.size());
        assertNull(opciones.get(ExcelExportService.OPCION_PIE_COMBO));
        ExcelExportService.DatosPieBloque pie = pieCuest.get(101L);
        assertEquals("1155 Carlos, 34, (Madrid) - Médico |@carlos| NOLOSABELOTODO", pie.concursante);
        assertEquals("12000", pie.resultado);
        assertEquals("JORNADA 115", pie.grabacion);
        assertEquals("Notas de plató", pie.notasGuion);
        assertEquals("Muy bueno", pie.valoracionGuionista);
        assertEquals("Carlos", pie.nombreHoja);
        assertEquals(Long.valueOf(201L), pie.idCombo);
        assertNotNull(pie.preguntaMultiplicadora);
        assertEquals(40L, pie.preguntaMultiplicadora.getId());
        assertEquals("Multi usada", pie.preguntaMultiplicadora.getPregunta());
        assertEquals("200\nok", pie.recEn(0));
        assertEquals("ok", pie.recEn(1));
        assertEquals("200", pie.recEn(2));
        assertEquals("", pie.recEn(3));
        assertEquals("fin", pie.recEn(4));
    }

    @Test
    void exportarExcel_noEncontradaLanzaIllegalArgument() {
        when(jornadaRepository.findById(1L)).thenReturn(Optional.empty());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.exportarExcel(1L));
        assertTrue(ex.getMessage().contains("no encontrada"));
    }

    @Test
    void obtenerCuestionariosDisponibles() {
        Cuestionario c = new Cuestionario();
        c.setId(8L);
        c.setNivel(Cuestionario.NivelCuestionario._1LS);
        c.setEstado(Cuestionario.EstadoCuestionario.aprobado);
        c.setTematica("Historia");
        c.setPreguntas(null);
        when(cuestionarioRepository.findByEstado(Cuestionario.EstadoCuestionario.aprobado))
            .thenReturn(Collections.singletonList(c));

        List<Map<String, Object>> result = jornadaService.obtenerCuestionariosDisponibles();

        assertEquals(1, result.size());
        assertEquals(8L, result.get(0).get("id"));
        assertEquals("_1LS", result.get(0).get("nivel"));
        assertEquals(0, result.get(0).get("totalPreguntas"));
    }

    @Test
    void obtenerCombosDisponibles() {
        Combo c = new Combo();
        c.setId(9L);
        c.setNivel(Combo.NivelCombo._5NLS);
        c.setEstado(Combo.EstadoCombo.aprobado);
        c.setTipo(Combo.TipoCombo.P);
        c.setTematica("Cine");
        when(comboRepository.findByEstado(Combo.EstadoCombo.aprobado)).thenReturn(Collections.singletonList(c));

        List<Map<String, Object>> result = jornadaService.obtenerCombosDisponibles();

        assertEquals(1, result.size());
        assertEquals(9L, result.get(0).get("id"));
        assertEquals("P", result.get(0).get("tipo"));
        assertEquals(0, result.get(0).get("totalPreguntas"));
    }

    @Test
    void esComboDerivado_falseYtrue() {
        when(nativeQuery.getSingleResult()).thenReturn(0L);
        assertFalse(jornadaService.esComboDerivado(4L));

        when(nativeQuery.getSingleResult()).thenReturn(2L);
        assertTrue(jornadaService.esComboDerivado(4L));
    }

    @Test
    void esComboDerivadoDeJornada_falseYtrue() {
        when(nativeQuery.getSingleResult()).thenReturn(0L);
        assertFalse(jornadaService.esComboDerivadoDeJornada(1L, 4L));

        when(nativeQuery.getSingleResult()).thenReturn(1L);
        assertTrue(jornadaService.esComboDerivadoDeJornada(1L, 4L));
    }

    @Test
    void reutilizarCuestionario_adjudicado() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Cuestionario cuest = new Cuestionario();
        cuest.setId(2L);
        cuest.setEstado(Cuestionario.EstadoCuestionario.adjudicado);
        jornada.setCuestionarios(new HashSet<>(Collections.singletonList(cuest)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(cuestionarioRepository.findById(2L)).thenReturn(Optional.of(cuest));
        when(cuestionarioService.cambiarEstadoAtomico(eq(2L),
            eq(Cuestionario.EstadoCuestionario.adjudicado),
            eq(Cuestionario.EstadoCuestionario.aprobado))).thenReturn(true);
        when(nativeQuery.getSingleResult()).thenReturn(0L);

        jornadaService.reutilizarCuestionario(1L, 2L, 4L);
        verify(cuestionarioService).cambiarEstadoAtomico(eq(2L),
            eq(Cuestionario.EstadoCuestionario.adjudicado),
            eq(Cuestionario.EstadoCuestionario.aprobado));
    }

    @Test
    void reutilizarCuestionario_grabadoFalla() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Cuestionario cuest = new Cuestionario();
        cuest.setId(2L);
        cuest.setEstado(Cuestionario.EstadoCuestionario.grabado);
        jornada.setCuestionarios(new HashSet<>(Collections.singletonList(cuest)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(cuestionarioRepository.findById(2L)).thenReturn(Optional.of(cuest));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.reutilizarCuestionario(1L, 2L, 4L));
        assertTrue(ex.getMessage().contains("grabado"));
        verify(cuestionarioService, never()).cambiarEstadoAtomico(any(), any(), any());
    }

    @Test
    void reutilizarCuestionario_asignadoAConcursanteFalla() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Cuestionario cuest = new Cuestionario();
        cuest.setId(2L);
        cuest.setEstado(Cuestionario.EstadoCuestionario.adjudicado);
        jornada.setCuestionarios(new HashSet<>(Collections.singletonList(cuest)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(cuestionarioRepository.findById(2L)).thenReturn(Optional.of(cuest));
        when(concursanteRepository.existsByCuestionario_Id(2L)).thenReturn(true);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.reutilizarCuestionario(1L, 2L, 4L));
        assertTrue(ex.getMessage().contains("grabado"));
        verify(cuestionarioService, never()).cambiarEstadoAtomico(any(), any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void reciclarComboEntero_registraUndo() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Combo combo = new Combo();
        combo.setId(3L);
        combo.setEstado(Combo.EstadoCombo.adjudicado);
        combo.setPreguntas(new HashSet<>(Arrays.asList(
                new com.lsnls.entity.PreguntaCombo(),
                new com.lsnls.entity.PreguntaCombo(),
                new com.lsnls.entity.PreguntaCombo())));
        jornada.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(comboRepository.findById(3L)).thenReturn(Optional.of(combo));
        when(jdbcTemplate.queryForObject(contains("historial_jornadas"), eq(Number.class), eq(1L), eq(3L)))
            .thenReturn(0L);
        when(undoService.snapshotFilas(anyString(), anyString(), any())).thenReturn(Collections.emptyList());
        when(undoService.snapshotFilasNuevas(anyString(), anyString(), any(), any())).thenReturn(Collections.emptyList());

        jornadaService.reciclarComboEntero(1L, 3L, 9L);

        verify(jdbcTemplate).execute(any(ConnectionCallback.class));
        verify(entityManager).clear();
        ArgumentCaptor<List<Map<String, Object>>> captor = ArgumentCaptor.forClass(List.class);
        verify(undoService).registrar(eq("reciclar_combo_entero"), anyString(), captor.capture());
        List<Map<String, Object>> acciones = captor.getValue();
        assertTrue(acciones.stream().anyMatch(a ->
                "actualizar_campos".equals(a.get("tipo"))
                        && "combos".equals(a.get("tabla"))
                        && Long.valueOf(3L).equals(((Number) a.get("id")).longValue())));
        assertTrue(deshacerAccionesConUndoReal(acciones).stream()
                .anyMatch(sql -> sql.contains("UPDATE combos SET") && sql.contains("`estado`")));
    }

    @Test
    void reciclarComboEntero_noAsignadoAJornada() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Combo asignado = new Combo();
        asignado.setId(8L);
        jornada.setCombos(new HashSet<>(Collections.singletonList(asignado)));
        Combo otro = new Combo();
        otro.setId(3L);
        otro.setEstado(Combo.EstadoCombo.adjudicado);
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(comboRepository.findById(3L)).thenReturn(Optional.of(otro));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.reciclarComboEntero(1L, 3L, 9L));
        assertTrue(ex.getMessage().contains("no está asignado"));
    }

    @Test
    void reciclarComboEntero_estadoIncorrecto() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Combo combo = new Combo();
        combo.setId(3L);
        combo.setEstado(Combo.EstadoCombo.borrador);
        combo.setPreguntas(new HashSet<>(Arrays.asList(
            new PreguntaCombo(), new PreguntaCombo(), new PreguntaCombo())));
        jornada.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(comboRepository.findById(3L)).thenReturn(Optional.of(combo));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.reciclarComboEntero(1L, 3L, 9L));
        assertTrue(ex.getMessage().contains("adjudicado"));
    }

    @Test
    void reciclarComboEntero_yaAprobadoConHistorial_noHaceNada() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Combo combo = new Combo();
        combo.setId(3L);
        combo.setEstado(Combo.EstadoCombo.aprobado);
        combo.setPreguntas(new HashSet<>(Arrays.asList(
            new PreguntaCombo(), new PreguntaCombo(), new PreguntaCombo())));
        jornada.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(comboRepository.findById(3L)).thenReturn(Optional.of(combo));
        when(jdbcTemplate.queryForObject(contains("historial_jornadas"), eq(Number.class), eq(1L), eq(3L)))
            .thenReturn(1L);

        jornadaService.reciclarComboEntero(1L, 3L, 9L);

        verify(jdbcTemplate, never()).execute(any(ConnectionCallback.class));
        verify(undoService, never()).registrar(eq("reciclar_combo_entero"), anyString(), any());
    }

    @Test
    void reciclarComboEntero_sinTresPreguntas() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Combo combo = new Combo();
        combo.setId(3L);
        combo.setEstado(Combo.EstadoCombo.grabado);
        combo.setPreguntas(new HashSet<>());
        jornada.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(comboRepository.findById(3L)).thenReturn(Optional.of(combo));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.reciclarComboEntero(1L, 3L, 9L));
        assertTrue(ex.getMessage().contains("exactamente 3"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void reciclarComboParcial_registraUndo() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Combo combo = new Combo();
        combo.setId(3L);
        combo.setEstado(Combo.EstadoCombo.adjudicado);
        combo.setNivel(Combo.NivelCombo.NORMAL);
        combo.setTipo(Combo.TipoCombo.P);
        Usuario creador = new Usuario();
        creador.setId(1L);
        combo.setCreacionUsuario(creador);

        Pregunta p1 = new Pregunta();
        p1.setId(10L);
        Pregunta p2 = new Pregunta();
        p2.setId(11L);
        Pregunta p3 = new Pregunta();
        p3.setId(12L);
        combo.setPreguntas(new HashSet<>(Arrays.asList(
                preguntaCombo(combo, p1, 1, "2"),
                preguntaCombo(combo, p2, 2, "3"),
                preguntaCombo(combo, p3, 3, "X"))));
        jornada.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(comboRepository.findById(3L)).thenReturn(Optional.of(combo));
        when(comboRepository.save(any(Combo.class))).thenAnswer(inv -> {
            Combo c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId(99L);
            }
            return c;
        });
        when(preguntaComboRepository.save(any(PreguntaCombo.class))).thenAnswer(inv -> inv.getArgument(0));
        when(undoService.snapshotFilas(anyString(), anyString(), any())).thenReturn(Collections.emptyList());
        when(undoService.snapshotFilasNuevas(anyString(), anyString(), any(), any())).thenReturn(Collections.emptyList());
        when(nativeQuery.getSingleResult()).thenReturn(0L);

        ReciclajeComboDTO dto = jornadaService.reciclarComboParcial(1L, 3L, 10L, 5L);

        assertEquals(99L, dto.getComboHijoId());
        assertEquals(3L, dto.getComboPadreId());
        assertEquals(Combo.EstadoCombo.adjudicado, combo.getEstado());
        assertEquals(10L, combo.getPreguntaUsadaId());
        ArgumentCaptor<Combo> comboCaptor = ArgumentCaptor.forClass(Combo.class);
        verify(comboRepository, org.mockito.Mockito.atLeastOnce()).save(comboCaptor.capture());
        assertTrue(comboCaptor.getAllValues().stream().anyMatch(c ->
                Long.valueOf(99L).equals(c.getId()) && c.getEstado() == Combo.EstadoCombo.borrador));
        ArgumentCaptor<List<Map<String, Object>>> captor = ArgumentCaptor.forClass(List.class);
        verify(undoService).registrar(eq("reciclar_combo_parcial"), anyString(), captor.capture());
        List<Map<String, Object>> acciones = captor.getValue();
        assertTrue(acciones.stream().anyMatch(a ->
                "eliminar_fila".equals(a.get("tipo")) && "combos".equals(a.get("tabla"))));
        assertTrue(acciones.stream().anyMatch(a ->
                "eliminar_filas".equals(a.get("tipo")) && "combos_preguntas".equals(a.get("tabla"))));
        List<String> sqls = deshacerAccionesConUndoReal(acciones);
        assertTrue(sqls.stream().anyMatch(sql -> sql.contains("DELETE FROM combos_preguntas")));
        assertTrue(sqls.stream().anyMatch(sql -> sql.contains("DELETE FROM combos WHERE id = ?")));
    }

    @Test
    void reciclarComboParcial_preguntaQueNoEstaEnElCombo() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Combo combo = new Combo();
        combo.setId(3L);
        combo.setEstado(Combo.EstadoCombo.adjudicado);
        Pregunta p1 = new Pregunta();
        p1.setId(10L);
        Pregunta p2 = new Pregunta();
        p2.setId(11L);
        Pregunta p3 = new Pregunta();
        p3.setId(12L);
        combo.setPreguntas(new HashSet<>(Arrays.asList(
            preguntaCombo(combo, p1, 1, "2"),
            preguntaCombo(combo, p2, 2, "3"),
            preguntaCombo(combo, p3, 3, "X"))));
        jornada.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(comboRepository.findById(3L)).thenReturn(Optional.of(combo));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.reciclarComboParcial(1L, 3L, 999L, 5L));
        assertTrue(ex.getMessage().contains("no pertenece"));
    }

    @Test
    void cancelarReciclajeCombo_registraUndo() {
        when(typedQuery.getSingleResult()).thenReturn(0L);
        Map<String, Object> histHijo = new HashMap<>();
        histHijo.put("id", 50L);
        histHijo.put("jornada_id", 1L);
        histHijo.put("notas", "RECICLAJE_PARCIAL_COMBO_HIJO;PADRE:3");
        Map<String, Object> histPadre = new HashMap<>();
        histPadre.put("id", 51L);
        histPadre.put("jornada_id", 1L);
        histPadre.put("notas", "RECICLAJE_PARCIAL_COMBO_PADRE:3");
        Map<String, Object> filaCombo = new HashMap<>();
        filaCombo.put("id", 9L);
        Combo hijo = new Combo();
        hijo.setId(9L);
        Pregunta exclusiva = new Pregunta();
        exclusiva.setId(77L);
        exclusiva.setEstado(Pregunta.EstadoPregunta.usada);
        exclusiva.setEstadoDisponibilidad(Pregunta.EstadoDisponibilidad.usada);
        hijo.setPreguntas(new HashSet<>(Collections.singletonList(
            preguntaCombo(hijo, exclusiva, 3, "1"))));
        Combo padre = new Combo();
        padre.setId(3L);
        padre.setPreguntaUsadaId(10L);
        when(undoService.snapshotFilas(eq("historial_jornadas"), eq("combo_id"), eq(9L)))
                .thenReturn(Collections.singletonList(histHijo));
        when(undoService.snapshotFilas(eq("historial_jornadas"), eq("combo_id"), eq(3L)))
                .thenReturn(Collections.singletonList(histPadre));
        when(undoService.snapshotFila(eq("combos"), eq(9L))).thenReturn(filaCombo);
        Map<String, Object> filaCp = new HashMap<>();
        filaCp.put("combo_id", 9L);
        filaCp.put("pregunta_id", 77L);
        when(undoService.snapshotFilas(eq("combos_preguntas"), eq("combo_id"), eq(9L)))
                .thenReturn(Collections.singletonList(filaCp));
        when(comboRepository.findById(9L)).thenReturn(Optional.of(hijo));
        when(comboRepository.findById(3L)).thenReturn(Optional.of(padre));
        when(nativeQuery.executeUpdate()).thenReturn(1);

        jornadaService.cancelarReciclajeCombo(1L, 9L);

        verify(comboService).borrarEnlacesCombo(hijo);
        verify(comboRepository).deleteById(9L);
        verify(preguntaService).liberarSiSoloQuedanEnCombo(Collections.singletonList(77L), 3L, 9L);
        assertEquals(10L, padre.getPreguntaUsadaId());
        verify(entityManager, never()).createNativeQuery(org.mockito.ArgumentMatchers.contains(
            "RECICLAJE_PARCIAL_COMBO_PADRE:%"));
        verify(undoService).registrar(eq("cancelar_reciclaje_combo"), anyString(), any());
    }

    @Test
    void cancelarReciclajeCombo_asignadoLanza() {
        when(typedQuery.getSingleResult()).thenReturn(1L);
        assertThrows(IllegalStateException.class, () -> jornadaService.cancelarReciclajeCombo(1L, 9L));
    }

    @Test
    void cancelarReciclajeCombo_noDerivadoLanza() {
        when(typedQuery.getSingleResult()).thenReturn(0L);
        when(undoService.snapshotFilas(anyString(), anyString(), any())).thenReturn(Collections.emptyList());
        assertThrows(IllegalArgumentException.class, () -> jornadaService.cancelarReciclajeCombo(1L, 9L));
    }

    private PreguntaCombo preguntaCombo(Combo combo, Pregunta pregunta, int posicion, String factor) {
        PreguntaCombo.PreguntaComboId id = new PreguntaCombo.PreguntaComboId();
        id.setComboId(combo.getId());
        id.setPreguntaId(pregunta.getId());
        PreguntaCombo pc = new PreguntaCombo();
        pc.setId(id);
        pc.setCombo(combo);
        pc.setPregunta(pregunta);
        pc.setPosicion(posicion);
        pc.setFactorMultiplicacion(factor);
        return pc;
    }

    @Test
    void reutilizarCombo_adjudicado() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Combo combo = new Combo();
        combo.setId(4L);
        combo.setEstado(Combo.EstadoCombo.adjudicado);
        jornada.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(comboRepository.findById(4L)).thenReturn(Optional.of(combo));
        when(comboService.cambiarEstadoAtomico(eq(4L),
            eq(Combo.EstadoCombo.adjudicado),
            eq(Combo.EstadoCombo.aprobado))).thenReturn(true);
        when(nativeQuery.getSingleResult()).thenReturn(0L);

        jornadaService.reutilizarCombo(1L, 4L, 4L);
        verify(comboService).cambiarEstadoAtomico(eq(4L),
            eq(Combo.EstadoCombo.adjudicado),
            eq(Combo.EstadoCombo.aprobado));
    }

    @Test
    void reutilizarCombo_grabadoAsignadoAConcursanteOk() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        Combo combo = new Combo();
        combo.setId(4L);
        combo.setEstado(Combo.EstadoCombo.grabado);
        jornada.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(comboRepository.findById(4L)).thenReturn(Optional.of(combo));
        when(concursanteRepository.existsByCombo_Id(4L)).thenReturn(true);
        when(comboService.cambiarEstadoAtomico(eq(4L),
            eq(Combo.EstadoCombo.grabado),
            eq(Combo.EstadoCombo.aprobado))).thenReturn(true);
        when(nativeQuery.getSingleResult()).thenReturn(0L);

        jornadaService.reutilizarCombo(1L, 4L, 4L);

        verify(comboService).cambiarEstadoAtomico(eq(4L),
            eq(Combo.EstadoCombo.grabado),
            eq(Combo.EstadoCombo.aprobado));
    }

    @Test
    void actualizar_camposYAsignaciones() {
        Jornada jornada = new Jornada();
        jornada.setId(1L);
        jornada.setEstado(Jornada.EstadoJornada.preparacion);
        Usuario usuario = new Usuario();
        usuario.setId(10L);
        usuario.setNombre("admin");
        jornada.setCreacionUsuario(usuario);
        jornada.setCuestionarios(new HashSet<>());
        jornada.setCombos(new HashSet<>());
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(jornadaRepository.save(any(Jornada.class))).thenAnswer(inv -> inv.getArgument(0));

        Cuestionario cuest = new Cuestionario();
        cuest.setId(2L);
        cuest.setEstado(Cuestionario.EstadoCuestionario.aprobado);
        cuest.setNivel(Cuestionario.NivelCuestionario.NORMAL);
        Combo combo = new Combo();
        combo.setId(4L);
        combo.setEstado(Combo.EstadoCombo.aprobado);
        combo.setNivel(Combo.NivelCombo.NORMAL);
        when(cuestionarioRepository.findById(2L)).thenReturn(Optional.of(cuest));
        when(comboRepository.findById(4L)).thenReturn(Optional.of(combo));
        when(cuestionarioService.cambiarEstadoAtomico(any(), any(), any())).thenReturn(true);
        when(comboService.cambiarEstadoAtomico(any(), any(), any())).thenReturn(true);

        JornadaDTO dto = new JornadaDTO();
        dto.setNombre("Nueva");
        dto.setFechaJornada(LocalDate.now());
        dto.setLugar("Set");
        dto.setNotas("n");
        dto.setCuestionarioIds(Collections.singletonList(2L));
        dto.setComboIds(Collections.singletonList(4L));

        JornadaDTO result = jornadaService.actualizar(1L, dto);
        assertEquals("Nueva", result.getNombre());
        verify(cuestionarioService).cambiarEstadoAtomico(eq(2L),
            eq(Cuestionario.EstadoCuestionario.aprobado),
            eq(Cuestionario.EstadoCuestionario.adjudicado));
        verify(comboService).cambiarEstadoAtomico(eq(4L),
            eq(Combo.EstadoCombo.aprobado),
            eq(Combo.EstadoCombo.adjudicado));
    }

    @Test
    void crear_asignaCuestionarioYComboComoAdjudicado() {
        when(jornadaRepository.existsByNombre("Jornada nueva")).thenReturn(false);
        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(usuarioMinimo()));
        Cuestionario cuest = new Cuestionario();
        cuest.setId(2L);
        cuest.setEstado(Cuestionario.EstadoCuestionario.aprobado);
        cuest.setNivel(Cuestionario.NivelCuestionario.NORMAL);
        Combo combo = new Combo();
        combo.setId(4L);
        combo.setEstado(Combo.EstadoCombo.aprobado);
        combo.setNivel(Combo.NivelCombo.NORMAL);
        when(cuestionarioRepository.findById(2L)).thenReturn(Optional.of(cuest));
        when(comboRepository.findById(4L)).thenReturn(Optional.of(combo));
        when(cuestionarioService.cambiarEstadoAtomico(eq(2L),
            eq(Cuestionario.EstadoCuestionario.aprobado),
            eq(Cuestionario.EstadoCuestionario.adjudicado))).thenReturn(true);
        when(comboService.cambiarEstadoAtomico(eq(4L),
            eq(Combo.EstadoCombo.aprobado),
            eq(Combo.EstadoCombo.adjudicado))).thenReturn(true);

        JornadaDTO dto = dtoMinimo();
        dto.setCuestionarioIds(Collections.singletonList(2L));
        dto.setComboIds(Collections.singletonList(4L));

        jornadaService.crear(dto, 10L);

        verify(cuestionarioService).cambiarEstadoAtomico(eq(2L),
            eq(Cuestionario.EstadoCuestionario.aprobado),
            eq(Cuestionario.EstadoCuestionario.adjudicado));
        verify(comboService).cambiarEstadoAtomico(eq(4L),
            eq(Combo.EstadoCombo.aprobado),
            eq(Combo.EstadoCombo.adjudicado));
    }

    @Test
    void actualizar_noPermiteQuitarCuestionarioGrabado() {
        Jornada jornada = jornadaBase();
        Cuestionario grabado = cuestionarioAdjudicado(2L);
        grabado.setEstado(Cuestionario.EstadoCuestionario.grabado);
        Cuestionario seQueda = cuestionarioAdjudicado(1L);
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(seQueda, grabado, null, null, null, null));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));

        JornadaDTO dto = dtoMinimo();
        dto.setCuestionarioIds(Arrays.asList(1L, null, null, null, null, null));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.actualizar(1L, dto));
        assertTrue(ex.getMessage().contains("asignado a un concursante"));
        verify(jornadaRepository, never()).save(any(Jornada.class));
    }

    @Test
    void actualizar_noPermiteQuitarCuestionarioAsignadoAConcursante() {
        Jornada jornada = jornadaBase();
        Cuestionario asignado = cuestionarioAdjudicado(2L);
        Cuestionario seQueda = cuestionarioAdjudicado(1L);
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(seQueda, asignado, null, null, null, null));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(concursanteRepository.existsByCuestionario_Id(2L)).thenReturn(true);

        JornadaDTO dto = dtoMinimo();
        dto.setCuestionarioIds(Arrays.asList(1L, null, null, null, null, null));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.actualizar(1L, dto));
        assertTrue(ex.getMessage().contains("asignado a un concursante"));
        verify(jornadaRepository, never()).save(any(Jornada.class));
    }

    @Test
    void actualizar_noPermiteQuitarComboGrabado() {
        Jornada jornada = jornadaBase();
        Combo grabado = comboAdjudicado(11L);
        grabado.setEstado(Combo.EstadoCombo.grabado);
        Combo seQueda = comboAdjudicado(10L);
        jornada.reemplazarCombosPorSlot(Arrays.asList(seQueda, grabado, null, null, null, null));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));

        JornadaDTO dto = dtoMinimo();
        dto.setComboIds(Arrays.asList(10L, null, null, null, null, null));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.actualizar(1L, dto));
        assertTrue(ex.getMessage().contains("asignado a un concursante"));
        verify(jornadaRepository, never()).save(any(Jornada.class));
    }

    @Test
    void actualizar_noPermiteQuitarComboAsignadoAConcursante() {
        Jornada jornada = jornadaBase();
        Combo asignado = comboAdjudicado(11L);
        Combo seQueda = comboAdjudicado(10L);
        jornada.reemplazarCombosPorSlot(Arrays.asList(seQueda, asignado, null, null, null, null));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(concursanteRepository.existsByCombo_Id(11L)).thenReturn(true);

        JornadaDTO dto = dtoMinimo();
        dto.setComboIds(Arrays.asList(10L, null, null, null, null, null));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> jornadaService.actualizar(1L, dto));
        assertTrue(ex.getMessage().contains("asignado a un concursante"));
        verify(jornadaRepository, never()).save(any(Jornada.class));
    }

    @Test
    void obtenerPorId_marcaComboAsignadoAConcursante() {
        Jornada jornada = jornadaBase();
        Combo combo = comboAdjudicado(11L);
        jornada.reemplazarCombosPorSlot(Arrays.asList(combo, null, null, null, null, null));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(concursanteRepository.existsByCombo_Id(11L)).thenReturn(true);

        Optional<JornadaDTO> result = jornadaService.obtenerPorId(1L);

        assertTrue(result.isPresent());
        assertTrue(result.get().getCombos().get(0).isAsignadoAConcursante());
    }

    @Test
    void obtenerPorId_multiplicadorMaximoEsElMasAlto() {
        Jornada jornada = jornadaBase();
        Combo combo = comboConFactores(11L, "X2", "X10", "X3");
        jornada.reemplazarCombosPorSlot(Arrays.asList(combo, null, null, null, null, null));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));

        Optional<JornadaDTO> result = jornadaService.obtenerPorId(1L);

        assertTrue(result.isPresent());
        assertEquals("X10", result.get().getCombos().get(0).getMultiplicadorMaximo());
    }

    @Test
    void actualizar_quitarHuecoMedioNoCompacta() {
        Jornada jornada = jornadaBase();
        Cuestionario c1 = cuestionarioAdjudicado(1L);
        Cuestionario c2 = cuestionarioAdjudicado(2L);
        Cuestionario c3 = cuestionarioAdjudicado(3L);
        Combo k1 = comboAdjudicado(10L);
        Combo k2 = comboAdjudicado(11L);
        Combo k3 = comboAdjudicado(12L);
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(c1, c2, c3, null, null, null));
        jornada.reemplazarCombosPorSlot(Arrays.asList(k1, k2, k3, null, null, null));
        when(jornadaRepository.findById(1L)).thenReturn(Optional.of(jornada));
        when(cuestionarioRepository.findById(1L)).thenReturn(Optional.of(c1));
        when(cuestionarioRepository.findById(3L)).thenReturn(Optional.of(c3));
        when(comboRepository.findById(10L)).thenReturn(Optional.of(k1));
        when(comboRepository.findById(12L)).thenReturn(Optional.of(k3));

        JornadaDTO dto = dtoMinimo();
        dto.setCuestionarioIds(Arrays.asList(1L, null, 3L, null, null, null));
        dto.setComboIds(Arrays.asList(10L, null, 12L, null, null, null));

        JornadaDTO result = jornadaService.actualizar(1L, dto);

        assertEquals(Arrays.asList(1L, null, 3L, null, null, null), result.getCuestionarioIds());
        assertEquals(Arrays.asList(10L, null, 12L, null, null, null), result.getComboIds());
        assertEquals(Cuestionario.EstadoCuestionario.aprobado, c2.getEstado());
        assertEquals(Combo.EstadoCombo.aprobado, k2.getEstado());
        assertNull(result.getCuestionarios().get(1));
        assertEquals(3L, result.getCuestionarios().get(2).getId());
        assertEquals(12L, result.getCombos().get(2).getId());
    }

    private Cuestionario cuestionarioAdjudicado(Long id) {
        Cuestionario c = new Cuestionario();
        c.setId(id);
        c.setEstado(Cuestionario.EstadoCuestionario.adjudicado);
        c.setNivel(Cuestionario.NivelCuestionario.NORMAL);
        return c;
    }

    private Combo comboAdjudicado(Long id) {
        Combo c = new Combo();
        c.setId(id);
        c.setEstado(Combo.EstadoCombo.adjudicado);
        c.setNivel(Combo.NivelCombo.NORMAL);
        return c;
    }

    private Combo comboConFactores(Long id, String... factores) {
        Combo combo = comboAdjudicado(id);
        Set<PreguntaCombo> preguntas = new HashSet<>();
        for (int i = 0; i < factores.length; i++) {
            Pregunta pregunta = new Pregunta();
            pregunta.setId(id * 10 + i);
            PreguntaCombo pc = new PreguntaCombo();
            pc.setCombo(combo);
            pc.setPregunta(pregunta);
            pc.setFactorMultiplicacion(factores[i]);
            pc.setPosicion(i + 1);
            preguntas.add(pc);
        }
        combo.setPreguntas(preguntas);
        return combo;
    }

    @SuppressWarnings("unchecked")
    private List<String> deshacerAccionesConUndoReal(List<Map<String, Object>> acciones) {
        try {
            UndoService realUndo = new UndoService();
            JdbcTemplate jdbc = org.mockito.Mockito.mock(JdbcTemplate.class);
            AuthorizationService auth = org.mockito.Mockito.mock(AuthorizationService.class);
            ReflectionTestUtils.setField(realUndo, "jdbcTemplate", jdbc);
            ReflectionTestUtils.setField(realUndo, "authorizationService", auth);
            Usuario usuario = usuarioMinimo();
            when(auth.getCurrentUser()).thenReturn(Optional.of(usuario));
            String json = new ObjectMapper().writeValueAsString(Collections.singletonMap("acciones", acciones));
            Map<String, Object> operacion = new HashMap<>();
            operacion.put("usuario_id", usuario.getId());
            operacion.put("deshecha", 0);
            operacion.put("fecha_creacion", java.sql.Timestamp.from(java.time.Instant.now()));
            operacion.put("datos_undo", json);
            operacion.put("descripcion", "reciclaje");
            when(jdbc.queryForList(anyString(), eq(77L))).thenReturn(Collections.singletonList(operacion));
            List<String> sqls = new java.util.ArrayList<>();
            org.mockito.stubbing.Answer<Integer> recoger = inv -> {
                sqls.add(inv.getArgument(0));
                return 1;
            };
            org.mockito.Mockito.lenient().when(jdbc.update(anyString(), any(Object.class))).thenAnswer(recoger);
            org.mockito.Mockito.lenient().when(jdbc.update(anyString(), any(), any())).thenAnswer(recoger);
            org.mockito.Mockito.lenient().when(jdbc.update(anyString(), any(), any(), any())).thenAnswer(recoger);
            realUndo.deshacer(77L);
            return sqls;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void listarContenidoOtras_soloMismaSemanaNatural() {
        // Semana lun 12 – dom 18 ene 2026; actual = miércoles 14
        Jornada domingoAnterior = jornadaBase();
        domingoAnterior.setId(10L);
        domingoAnterior.setFechaJornada(LocalDate.of(2026, 1, 11));
        domingoAnterior.setNombre("J10");
        ponerCuestionarioLibre(domingoAnterior, 100L);

        Jornada lunes = jornadaBase();
        lunes.setId(11L);
        lunes.setFechaJornada(LocalDate.of(2026, 1, 12));
        lunes.setNombre("J11");
        ponerCuestionarioLibre(lunes, 110L);

        Jornada martes = jornadaBase();
        martes.setId(12L);
        martes.setFechaJornada(LocalDate.of(2026, 1, 13));
        martes.setNombre("J12");
        ponerCuestionarioLibre(martes, 120L);

        Jornada actual = jornadaBase();
        actual.setId(13L);
        actual.setFechaJornada(LocalDate.of(2026, 1, 14));
        actual.setNombre("J13");

        Jornada viernes = jornadaBase();
        viernes.setId(14L);
        viernes.setFechaJornada(LocalDate.of(2026, 1, 16));
        viernes.setNombre("J14");
        ponerCuestionarioLibre(viernes, 140L);

        Jornada domingo = jornadaBase();
        domingo.setId(15L);
        domingo.setFechaJornada(LocalDate.of(2026, 1, 18));
        domingo.setNombre("J15");
        ponerCuestionarioLibre(domingo, 150L);

        Jornada lunesSiguiente = jornadaBase();
        lunesSiguiente.setId(16L);
        lunesSiguiente.setFechaJornada(LocalDate.of(2026, 1, 19));
        lunesSiguiente.setNombre("J16");
        ponerCuestionarioLibre(lunesSiguiente, 160L);

        stubAlrededor(domingoAnterior, lunes, martes, actual, viernes, domingo, lunesSiguiente);

        List<Long> ids = new java.util.ArrayList<>();
        for (Map<String, Object> item : jornadaService.listarContenidoOtras(13L, "cuestionarios")) {
            ids.add((Long) item.get("id"));
        }
        assertEquals(Arrays.asList(110L, 120L, 140L, 150L), ids);
    }

    @Test
    void listarContenidoOtras_ignoraJornadasSinFecha() {
        Jornada reciente = jornadaBase();
        reciente.setId(841L);
        reciente.setFechaJornada(LocalDate.of(2026, 10, 21));

        Jornada sinFecha = jornadaBase();
        sinFecha.setId(3L);
        sinFecha.setFechaJornada(null);
        sinFecha.setNombre("JORNADA 10");
        ponerCuestionarioLibre(sinFecha, 999L);

        Jornada anterior = jornadaBase();
        anterior.setId(840L);
        anterior.setFechaJornada(LocalDate.of(2026, 10, 20));
        ponerCuestionarioLibre(anterior, 140L);

        stubAlrededor(reciente, sinFecha, anterior);

        List<Long> ids = new java.util.ArrayList<>();
        for (Map<String, Object> item : jornadaService.listarContenidoOtras(841L, "cuestionarios")) {
            ids.add((Long) item.get("id"));
        }
        assertEquals(Collections.singletonList(140L), ids);
    }

    @Test
    void listarContenidoOtras_soloSinAsignarAConcursante() {
        Jornada actual = jornadaBase();
        Jornada otra = jornadaBase();
        otra.setId(2L);
        otra.setNombre("Jornada Barcelona");

        Cuestionario ocupado = new Cuestionario();
        ocupado.setId(19L);
        ocupado.setTematica("HISTORIA");
        ocupado.setEstado(Cuestionario.EstadoCuestionario.grabado);
        Cuestionario libre = new Cuestionario();
        libre.setId(30L);
        libre.setTematica("CINE");
        libre.setEstado(Cuestionario.EstadoCuestionario.adjudicado);
        otra.reemplazarCuestionariosPorSlot(Arrays.asList(ocupado, libre, null, null, null, null));

        Combo comboOcupado = new Combo();
        comboOcupado.setId(7L);
        comboOcupado.setTematica("ARTE");
        comboOcupado.setEstado(Combo.EstadoCombo.grabado);
        Combo comboLibre = new Combo();
        comboLibre.setId(40L);
        comboLibre.setTematica("MÚSICA");
        comboLibre.setEstado(Combo.EstadoCombo.adjudicado);
        otra.reemplazarCombosPorSlot(Arrays.asList(comboOcupado, comboLibre, null, null, null, null));

        stubAlrededor(actual, otra);
        when(concursanteRepository.existsByCuestionario_Id(19L)).thenReturn(true);
        when(concursanteRepository.existsByCuestionario_Id(30L)).thenReturn(false);
        when(concursanteRepository.existsByCombo_Id(7L)).thenReturn(true);
        when(concursanteRepository.existsByCombo_Id(40L)).thenReturn(false);

        List<Map<String, Object>> cuestionarios = jornadaService.listarContenidoOtras(1L, "cuestionarios");
        assertEquals(1, cuestionarios.size());
        assertEquals(30L, cuestionarios.get(0).get("id"));
        assertEquals("Jornada Barcelona", cuestionarios.get(0).get("jornadaNombre"));

        List<Map<String, Object>> combos = jornadaService.listarContenidoOtras(1L, "combos");
        assertEquals(1, combos.size());
        assertEquals(40L, combos.get(0).get("id"));
    }

    @Test
    void listarContenidoOtras_descartaEstadosNoAsignables() {
        Jornada actual = jornadaBase();
        Jornada otra = jornadaBase();
        otra.setId(2L);
        otra.setNombre("Jornada Barcelona");

        Cuestionario borrador = new Cuestionario();
        borrador.setId(31L);
        borrador.setEstado(Cuestionario.EstadoCuestionario.borrador);
        Cuestionario aprobado = new Cuestionario();
        aprobado.setId(32L);
        aprobado.setEstado(Cuestionario.EstadoCuestionario.aprobado);
        otra.reemplazarCuestionariosPorSlot(Arrays.asList(borrador, aprobado, null, null, null, null));

        Combo comboCorregir = new Combo();
        comboCorregir.setId(41L);
        comboCorregir.setEstado(Combo.EstadoCombo.corregir);
        Combo comboAprobado = new Combo();
        comboAprobado.setId(42L);
        comboAprobado.setEstado(Combo.EstadoCombo.aprobado);
        otra.reemplazarCombosPorSlot(Arrays.asList(comboCorregir, comboAprobado, null, null, null, null));

        stubAlrededor(actual, otra);
        when(concursanteRepository.existsByCuestionario_Id(32L)).thenReturn(false);
        when(concursanteRepository.existsByCombo_Id(42L)).thenReturn(false);

        List<Map<String, Object>> cuestionarios = jornadaService.listarContenidoOtras(1L, "cuestionarios");
        assertEquals(1, cuestionarios.size());
        assertEquals(32L, cuestionarios.get(0).get("id"));

        List<Map<String, Object>> combos = jornadaService.listarContenidoOtras(1L, "combos");
        assertEquals(1, combos.size());
        assertEquals(42L, combos.get(0).get("id"));
    }

    @Test
    void listarContenidoOtras_comboDerivadoCompletoSeLista() {
        Jornada actual = jornadaBase();
        Jornada otra = jornadaBase();
        otra.setId(2L);
        otra.setNombre("Jornada Barcelona");
        Combo derivado = comboTresPreguntas(40L);
        derivado.setEstado(Combo.EstadoCombo.adjudicado);
        otra.reemplazarCombosPorSlot(Arrays.asList(derivado, null, null, null, null, null));
        stubAlrededor(actual, otra);
        when(concursanteRepository.existsByCombo_Id(40L)).thenReturn(false);
        when(nativeQuery.getResultList()).thenReturn(Collections.singletonList(40L));

        List<Map<String, Object>> combos = jornadaService.listarContenidoOtras(1L, "combos");

        assertEquals(1, combos.size());
        assertEquals(40L, combos.get(0).get("id"));
    }

    @Test
    void listarContenidoOtras_comboDerivadoBorradorSeOculta() {
        Jornada actual = jornadaBase();
        Jornada otra = jornadaBase();
        otra.setId(2L);
        Combo derivado = new Combo();
        derivado.setId(40L);
        derivado.setEstado(Combo.EstadoCombo.borrador);
        otra.reemplazarCombosPorSlot(Arrays.asList(derivado, null, null, null, null, null));
        stubAlrededor(actual, otra);
        when(nativeQuery.getResultList()).thenReturn(Collections.singletonList(40L));

        List<Map<String, Object>> combos = jornadaService.listarContenidoOtras(1L, "combos");

        assertTrue(combos.isEmpty());
    }

    private Jornada jornadaDestino(String nombre) {
        Jornada destino = jornadaBase();
        destino.setId(2L);
        destino.setNombre(nombre);
        when(jornadaRepository.findById(2L)).thenReturn(Optional.of(destino));
        return destino;
    }

    @Test
    void registrarArrastre_cuestionario_noRepiteLaPalabraJornada() {
        jornadaDestino("Jornada Madrid");
        Cuestionario cuestionario = new Cuestionario();
        cuestionario.setId(30L);
        when(cuestionarioRepository.findById(30L)).thenReturn(Optional.of(cuestionario));

        jornadaService.registrarArrastre(2L, "cuestionarios", 30L);

        assertEquals("Arrastrado a Jornada Madrid", cuestionario.getNotasDireccion());
        verify(cuestionarioRepository).save(cuestionario);
    }

    @Test
    void registrarArrastre_combo_conservaNotasPreviasYNoDuplica() {
        jornadaDestino("Jornada Madrid");
        Combo combo = new Combo();
        combo.setId(40L);
        combo.setNotasDireccion("Revisar audio");
        when(comboRepository.findById(40L)).thenReturn(Optional.of(combo));

        jornadaService.registrarArrastre(2L, "combos", 40L);
        jornadaService.registrarArrastre(2L, "combos", 40L);

        assertEquals("Revisar audio\nArrastrado a Jornada Madrid", combo.getNotasDireccion());
    }

    @Test
    void registrarArrastre_comboRecicladoLanzaError() {
        jornadaDestino("Jornada Madrid");
        Combo combo = new Combo();
        combo.setId(40L);
        when(comboRepository.findById(40L)).thenReturn(Optional.of(combo));
        when(nativeQuery.getSingleResult()).thenReturn(1L);

        assertThrows(IllegalStateException.class, () -> jornadaService.registrarArrastre(2L, "combos", 40L));
        verify(comboRepository, never()).save(any(Combo.class));
    }

    @Test
    void quitarArrastre_eliminaSoloLaMarca() {
        jornadaDestino("Jornada Madrid");
        Cuestionario cuestionario = new Cuestionario();
        cuestionario.setId(30L);
        cuestionario.setNotasDireccion("Revisar audio\nArrastrado a Jornada Madrid");
        when(cuestionarioRepository.findById(30L)).thenReturn(Optional.of(cuestionario));

        jornadaService.quitarArrastre(2L, "cuestionarios", 30L);

        assertEquals("Revisar audio", cuestionario.getNotasDireccion());
    }

    @Test
    void quitarArrastre_dejaNotasVaciasANulo() {
        jornadaDestino("Jornada Madrid");
        Combo combo = new Combo();
        combo.setId(40L);
        combo.setNotasDireccion("Arrastrado a Jornada Madrid");
        when(comboRepository.findById(40L)).thenReturn(Optional.of(combo));

        jornadaService.quitarArrastre(2L, "combos", 40L);

        assertNull(combo.getNotasDireccion());
    }

    @Test
    void reciclarComboParcial_usaJornadaDueñaSiLaSolicitadaNoLoTiene() {
        Jornada solicitada = new Jornada();
        solicitada.setId(7L);
        Jornada dueña = new Jornada();
        dueña.setId(5L);
        Combo combo = comboTresPreguntas(28L);
        dueña.setCombos(new HashSet<>(Collections.singletonList(combo)));
        when(jornadaRepository.findById(7L)).thenReturn(Optional.of(solicitada));
        when(jornadaRepository.findById(5L)).thenReturn(Optional.of(dueña));
        when(comboRepository.findById(28L)).thenReturn(Optional.of(combo));
        when(comboRepository.save(any(Combo.class))).thenAnswer(inv -> {
            Combo c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId(76L);
            }
            return c;
        });
        when(preguntaComboRepository.save(any(PreguntaCombo.class))).thenAnswer(inv -> inv.getArgument(0));
        when(undoService.snapshotFilasNuevas(anyString(), anyString(), any(), any())).thenReturn(Collections.emptyList());
        when(nativeQuery.getResultList()).thenReturn(Collections.singletonList(5L));

        ReciclajeComboDTO dto = jornadaService.reciclarComboParcial(7L, 28L, 10L, 9L);

        assertEquals(5L, dto.getJornadaId());
        assertEquals(28L, dto.getComboPadreId());
        assertEquals(76L, dto.getComboHijoId());
    }

    @Test
    void reciclarComboParcial_hijoCompletoCreaNieto() {
        Combo hijo = comboTresPreguntas(28L);
        hijo.setEstado(Combo.EstadoCombo.grabado);
        Jornada jornada = new Jornada();
        jornada.setId(2L);
        jornada.setCombos(new HashSet<>(Collections.singletonList(hijo)));
        when(jornadaRepository.findById(2L)).thenReturn(Optional.of(jornada));
        when(comboRepository.findById(28L)).thenReturn(Optional.of(hijo));
        when(comboRepository.save(any(Combo.class))).thenAnswer(inv -> {
            Combo c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId(76L);
            }
            return c;
        });
        when(preguntaComboRepository.save(any(PreguntaCombo.class))).thenAnswer(inv -> inv.getArgument(0));
        when(undoService.snapshotFilasNuevas(anyString(), anyString(), any(), any())).thenReturn(Collections.emptyList());

        ReciclajeComboDTO dto = jornadaService.reciclarComboParcial(2L, 28L, 10L, 9L);

        assertEquals(76L, dto.getComboHijoId());
        assertEquals(28L, dto.getComboPadreId());
        assertEquals(10L, hijo.getPreguntaUsadaId());
    }

    @Test
    void reciclarComboParcial_sinJornadaDueñaLanzaError() {
        Jornada solicitada = new Jornada();
        solicitada.setId(7L);
        Combo combo = comboTresPreguntas(28L);
        when(jornadaRepository.findById(7L)).thenReturn(Optional.of(solicitada));
        when(comboRepository.findById(28L)).thenReturn(Optional.of(combo));
        when(nativeQuery.getResultList()).thenReturn(Collections.emptyList());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> jornadaService.reciclarComboParcial(7L, 28L, 10L, 9L));
        assertTrue(ex.getMessage().contains("no está asignado a ninguna jornada"));
    }

    @Test
    void reciclarComboParcial_comboAsignadoAConcursanteAunqueNoEsteEnSuJornada() {
        Jornada jornadaConcursante = new Jornada();
        jornadaConcursante.setId(7L);
        Combo combo = comboTresPreguntas(28L);
        combo.setEstado(Combo.EstadoCombo.grabado);
        Concursante concursante = new Concursante();
        concursante.setId(3L);
        concursante.setCombo(combo);
        concursante.setJornada(jornadaConcursante);
        when(jornadaRepository.findById(7L)).thenReturn(Optional.of(jornadaConcursante));
        when(comboRepository.findById(28L)).thenReturn(Optional.of(combo));
        when(concursanteRepository.findFirstByCombo_Id(28L)).thenReturn(Optional.of(concursante));
        when(comboRepository.save(any(Combo.class))).thenAnswer(inv -> {
            Combo c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId(76L);
            }
            return c;
        });
        when(preguntaComboRepository.save(any(PreguntaCombo.class))).thenAnswer(inv -> inv.getArgument(0));
        when(undoService.snapshotFilasNuevas(anyString(), anyString(), any(), any())).thenReturn(Collections.emptyList());

        ReciclajeComboDTO dto = jornadaService.reciclarComboParcial(7L, 28L, 10L, 9L);

        assertEquals(7L, dto.getJornadaId());
        assertEquals(28L, dto.getComboPadreId());
        assertEquals(76L, dto.getComboHijoId());
        assertEquals(10L, combo.getPreguntaUsadaId());
    }

    @Test
    void reciclarComboParcial_comboDeOtraJornadaAsignadoAlConcursanteUsaLaDelConcursante() {
        Jornada jornadaConcursante = new Jornada();
        jornadaConcursante.setId(7L);
        Jornada dueña = new Jornada();
        dueña.setId(5L);
        Combo combo = comboTresPreguntas(28L);
        dueña.setCombos(new HashSet<>(Collections.singletonList(combo)));
        Concursante concursante = new Concursante();
        concursante.setId(3L);
        concursante.setCombo(combo);
        concursante.setJornada(jornadaConcursante);
        when(jornadaRepository.findById(7L)).thenReturn(Optional.of(jornadaConcursante));
        when(jornadaRepository.findById(5L)).thenReturn(Optional.of(dueña));
        when(comboRepository.findById(28L)).thenReturn(Optional.of(combo));
        when(concursanteRepository.findFirstByCombo_Id(28L)).thenReturn(Optional.of(concursante));
        when(comboRepository.save(any(Combo.class))).thenAnswer(inv -> {
            Combo c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId(76L);
            }
            return c;
        });
        when(preguntaComboRepository.save(any(PreguntaCombo.class))).thenAnswer(inv -> inv.getArgument(0));
        when(undoService.snapshotFilasNuevas(anyString(), anyString(), any(), any())).thenReturn(Collections.emptyList());

        ReciclajeComboDTO dto = jornadaService.reciclarComboParcial(7L, 28L, 10L, 9L);

        assertEquals(7L, dto.getJornadaId());
        assertEquals(76L, dto.getComboHijoId());
    }

    @Test
    void registrarArrastre_comboDerivadoCompletoSePermite() {
        jornadaDestino("Jornada Madrid");
        Combo combo = comboTresPreguntas(40L);
        combo.setEstado(Combo.EstadoCombo.adjudicado);
        when(comboRepository.findById(40L)).thenReturn(Optional.of(combo));
        when(nativeQuery.getSingleResult()).thenReturn(1L);

        jornadaService.registrarArrastre(2L, "combos", 40L);

        assertTrue(combo.getNotasDireccion().contains("Arrastrado a Jornada Madrid"));
        verify(comboRepository).save(combo);
    }

    private Combo comboTresPreguntas(Long id) {
        Combo combo = new Combo();
        combo.setId(id);
        combo.setEstado(Combo.EstadoCombo.adjudicado);
        combo.setNivel(Combo.NivelCombo.NORMAL);
        combo.setTipo(Combo.TipoCombo.P);
        Usuario creador = new Usuario();
        creador.setId(1L);
        combo.setCreacionUsuario(creador);
        Pregunta p1 = new Pregunta();
        p1.setId(10L);
        Pregunta p2 = new Pregunta();
        p2.setId(11L);
        Pregunta p3 = new Pregunta();
        p3.setId(12L);
        combo.setPreguntas(new HashSet<>(Arrays.asList(
                preguntaCombo(combo, p1, 1, "2"),
                preguntaCombo(combo, p2, 2, "3"),
                preguntaCombo(combo, p3, 3, "X"))));
        return combo;
    }
}
