package com.lsnls.service;

import com.lsnls.dto.CrearComboDTO;
import com.lsnls.entity.Combo;
import com.lsnls.entity.Combo.EstadoCombo;
import com.lsnls.entity.Combo.NivelCombo;
import com.lsnls.entity.Pregunta;
import com.lsnls.entity.PreguntaCombo;
import com.lsnls.entity.Usuario;
import com.lsnls.repository.ComboRepository;
import com.lsnls.repository.PreguntaComboRepository;
import com.lsnls.repository.PreguntaRepository;
import com.lsnls.repository.TematicaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import javax.persistence.EntityManager;
import javax.persistence.Query;
import javax.persistence.TypedQuery;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ComboServiceTest {

    @Mock private ComboRepository comboRepository;
    @Mock private PreguntaRepository preguntaRepository;
    @Mock private PreguntaComboRepository preguntaComboRepository;
    @Mock private TematicaRepository tematicaRepository;
    @Mock private EntityManager entityManager;
    @Mock private UndoService undoService;
    @Mock private AuthorizationService authorizationService;
    @Mock private PreguntaService preguntaService;
    @Mock private TypedQuery<Object> typedQuery;
    @Mock private Query nativeQuery;

    @InjectMocks
    private ComboService comboService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(entityManager.createQuery(anyString(), any(Class.class))).thenReturn((TypedQuery) typedQuery);
        when(entityManager.createQuery(anyString())).thenReturn(typedQuery);
        when(typedQuery.setParameter(anyString(), nullable(Object.class))).thenReturn(typedQuery);
        when(typedQuery.setParameter(anyInt(), nullable(Object.class))).thenReturn(typedQuery);
        when(typedQuery.setMaxResults(anyInt())).thenReturn(typedQuery);
        when(typedQuery.getSingleResult()).thenReturn(0L);
        when(typedQuery.getResultList()).thenReturn(Collections.emptyList());

        when(entityManager.createNativeQuery(anyString())).thenReturn(nativeQuery);
        when(nativeQuery.setParameter(anyString(), nullable(Object.class))).thenReturn(nativeQuery);
        when(nativeQuery.setParameter(anyInt(), nullable(Object.class))).thenReturn(nativeQuery);
        when(nativeQuery.getSingleResult()).thenReturn(0L);
        when(nativeQuery.getResultList()).thenReturn(Collections.emptyList());
        when(nativeQuery.executeUpdate()).thenReturn(1);

        when(preguntaService.estaAsignadaEnComboOCuestionario(nullable(Long.class))).thenReturn(false);
        when(preguntaService.bloqueaReasignacionPorEnlace(nullable(Long.class), nullable(Pregunta.EstadoDisponibilidad.class)))
            .thenReturn(false);
        when(undoService.snapshotFila(anyString(), any())).thenReturn(Collections.singletonMap("id", 1L));
        when(undoService.snapshotFilas(anyString(), anyString(), any())).thenReturn(Collections.emptyList());
        when(comboRepository.save(any(Combo.class))).thenAnswer(inv -> {
            Combo c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId(1L);
            }
            return c;
        });
    }

    private Usuario usuarioMinimo() {
        Usuario u = new Usuario();
        u.setId(4L);
        u.setNombre("guion");
        u.setRol(Usuario.RolUsuario.ROLE_GUION);
        return u;
    }

    private Combo comboBase() {
        Combo c = new Combo();
        c.setId(1L);
        c.setEstado(EstadoCombo.borrador);
        c.setNivel(NivelCombo.NORMAL);
        c.setTipo(Combo.TipoCombo.P);
        c.setTematica("Cine");
        c.setCreacionUsuario(usuarioMinimo());
        c.setPreguntas(new HashSet<>());
        return c;
    }

    private Pregunta preguntaNivel5(Long id) {
        Pregunta p = new Pregunta();
        p.setId(id);
        p.setNivel(Pregunta.NivelPregunta._5LS);
        p.setEstado(Pregunta.EstadoPregunta.aprobada);
        p.setEstadoDisponibilidad(Pregunta.EstadoDisponibilidad.disponible);
        p.setPregunta("P" + id);
        p.setRespuesta("R" + id);
        p.setTematica("T");
        p.setCreacionUsuario(usuarioMinimo());
        return p;
    }

    @Test
    void crear_fuerzaBorrador() {
        Combo c = new Combo();
        c.setNivel(NivelCombo._5LS);
        c.setEstado(EstadoCombo.aprobado);
        c.setCreacionUsuario(usuarioMinimo());

        Combo saved = comboService.crear(c);

        assertEquals(EstadoCombo.borrador, saved.getEstado());
        assertNotNull(saved.getFechaCreacion());
    }

    @Test
    void obtenerTodos_yPorId() {
        when(comboRepository.findAll()).thenReturn(Collections.singletonList(comboBase()));
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(comboRepository.findById(9L)).thenReturn(Optional.empty());

        assertEquals(1, comboService.obtenerTodos().size());
        assertTrue(comboService.obtenerPorId(1L).isPresent());
        assertFalse(comboService.obtenerPorId(9L).isPresent());
    }

    @Test
    void validarTransicionEstado_mismasONulasOk() {
        comboService.validarTransicionEstado(null, EstadoCombo.revisar, false);
        comboService.validarTransicionEstado(EstadoCombo.borrador, EstadoCombo.borrador, false);
    }

    @Test
    void validarTransicionEstado_adminPuedeCualquiera() {
        comboService.validarTransicionEstado(EstadoCombo.aprobado, EstadoCombo.borrador, true);
    }

    @Test
    void validarTransicionEstado_noAdminOkYProhibida() {
        comboService.validarTransicionEstado(EstadoCombo.borrador, EstadoCombo.revisar, false);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> comboService.validarTransicionEstado(EstadoCombo.borrador, EstadoCombo.aprobado, false));
        assertTrue(ex.getMessage().contains("no permitida"));
    }

    @Test
    void cambiarEstado_noEncontrado() {
        when(typedQuery.getResultList()).thenReturn(Collections.emptyList());
        assertNull(comboService.cambiarEstado(1L, EstadoCombo.revisar));
    }

    @Test
    void cambiarEstado_adminARevisarSinCompletar() {
        Combo c = comboBase();
        when(typedQuery.getResultList()).thenReturn(Collections.singletonList(c));

        Combo result = comboService.cambiarEstado(1L, EstadoCombo.revisar, true);

        assertEquals(EstadoCombo.revisar, result.getEstado());
        verify(comboRepository).save(c);
    }

    @Test
    void cambiarEstado_noAdminExigeCompleto() {
        Combo c = comboBase();
        when(typedQuery.getResultList()).thenReturn(Collections.singletonList(c));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> comboService.cambiarEstado(1L, EstadoCombo.revisar, false));
        assertTrue(ex.getMessage().contains("exactamente 3"));
    }

    @Test
    void cambiarEstado_noAdminAprobadoTambienExigeCompleto() {
        Combo c = comboBase();
        c.setEstado(EstadoCombo.revisar);
        when(typedQuery.getResultList()).thenReturn(Collections.singletonList(c));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> comboService.cambiarEstado(1L, EstadoCombo.aprobado, false));
        assertTrue(ex.getMessage().contains("exactamente 3"));
    }

    @Test
    void agregarPregunta_entidadesFaltantes() {
        when(comboRepository.findById(1L)).thenReturn(Optional.empty());
        when(preguntaRepository.findById(5L)).thenReturn(Optional.empty());
        assertFalse(comboService.agregarPregunta(1L, 5L, 2, 1));
    }

    @Test
    void agregarPregunta_noAprobada() {
        Pregunta p = preguntaNivel5(5L);
        p.setEstado(Pregunta.EstadoPregunta.borrador);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(p));
        RuntimeException ex = assertThrows(RuntimeException.class,
            () -> comboService.agregarPregunta(1L, 5L, 2, 1));
        assertTrue(ex.getMessage().contains("aprobada"));
        assertTrue(ex.getMessage().contains("borrador"));
    }

    @Test
    void agregarPregunta_usadaPorEstadoBloqueaConMensajeClaro() {
        Pregunta p = preguntaNivel5(5L);
        p.setEstado(Pregunta.EstadoPregunta.usada);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(p));
        RuntimeException ex = assertThrows(RuntimeException.class,
            () -> comboService.agregarPregunta(1L, 5L, 2, 1));
        assertTrue(ex.getMessage().contains("usada"));
    }

    @Test
    void agregarPregunta_aceptaNivelDistintoDe5() {
        Pregunta p = preguntaNivel5(5L);
        p.setNivel(Pregunta.NivelPregunta._1LS);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(p));
        when(preguntaComboRepository.existsById(any())).thenReturn(false);

        assertTrue(comboService.agregarPregunta(1L, 5L, 2, 1));
        verify(entityManager, atLeastOnce()).createNativeQuery(org.mockito.ArgumentMatchers.contains("INSERT INTO combos_preguntas"));
        verify(preguntaComboRepository, never()).save(any(PreguntaCombo.class));
    }

    @Test
    void agregarPregunta_yaExiste() {
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(preguntaNivel5(5L)));
        when(preguntaComboRepository.existsById(any())).thenReturn(true);
        RuntimeException ex = assertThrows(RuntimeException.class,
            () -> comboService.agregarPregunta(1L, 5L, 2, 1));
        assertTrue(ex.getMessage().contains("ya est"));
    }

    @Test
    void agregarPregunta_ok() {
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(preguntaNivel5(5L)));
        when(preguntaComboRepository.existsById(any())).thenReturn(false);

        assertTrue(comboService.agregarPregunta(1L, 5L, 2, 1));
        verify(entityManager, atLeastOnce()).createNativeQuery(org.mockito.ArgumentMatchers.contains("INSERT INTO combos_preguntas"));
        verify(nativeQuery, atLeastOnce()).executeUpdate();
        verify(preguntaComboRepository, never()).save(any(PreguntaCombo.class));
    }

    @Test
    void agregarPregunta_okPromueveVerificada() {
        Pregunta p = preguntaNivel5(5L);
        p.setEstado(Pregunta.EstadoPregunta.verificada);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(p));
        when(preguntaComboRepository.existsById(any())).thenReturn(false);
        java.util.List<String> sqls = new java.util.ArrayList<>();
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            sqls.add(inv.getArgument(0));
            return nativeQuery;
        });

        assertTrue(comboService.agregarPregunta(1L, 5L, 2, 1));
        assertEquals(Pregunta.EstadoPregunta.verificada, p.getEstado());
        assertEquals(1, sqls.stream().filter(sql -> sql.startsWith("UPDATE preguntas")).count());
        assertTrue(sqls.stream().anyMatch(sql -> sql.contains("estado = 'usada'")));
        assertFalse(sqls.stream().anyMatch(sql -> sql.contains("estado = 'verificada'")));
        assertTrue(indiceUpdatePreguntas(sqls) < indiceInsertCombo(sqls));
        verify(preguntaComboRepository, never()).save(any(PreguntaCombo.class));
    }

    @Test
    void agregarPregunta_aceptaLiberada() {
        Pregunta p = preguntaNivel5(5L);
        p.setEstadoDisponibilidad(Pregunta.EstadoDisponibilidad.liberada);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(p));
        when(preguntaComboRepository.existsById(any())).thenReturn(false);

        assertTrue(comboService.agregarPregunta(1L, 5L, 2, 1));
        verify(entityManager, atLeastOnce()).createNativeQuery(org.mockito.ArgumentMatchers.contains("INSERT INTO combos_preguntas"));
        verify(preguntaComboRepository, never()).save(any(PreguntaCombo.class));
    }

    @Test
    void agregarPregunta_usadaBloquea() {
        Pregunta p = preguntaNivel5(5L);
        p.setEstadoDisponibilidad(Pregunta.EstadoDisponibilidad.usada);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(p));

        RuntimeException ex = assertThrows(RuntimeException.class,
            () -> comboService.agregarPregunta(1L, 5L, 2, 1));
        assertTrue(ex.getMessage().contains("ya está asignada"));
    }

    @Test
    void agregarPregunta_sobranteReciclajeAunqueEstadoUsada() {
        Pregunta p = preguntaNivel5(5L);
        p.setEstado(Pregunta.EstadoPregunta.usada);
        p.setEstadoDisponibilidad(Pregunta.EstadoDisponibilidad.usada);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(p));
        when(preguntaService.esSobranteDeReciclaje(5L)).thenReturn(true);
        when(preguntaComboRepository.existsById(any())).thenReturn(false);
        java.util.List<String> sqls = new java.util.ArrayList<>();
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            sqls.add(inv.getArgument(0));
            return nativeQuery;
        });

        assertTrue(comboService.agregarPregunta(1L, 5L, 2, 1));
        verify(entityManager).detach(p);
        assertEquals(1, sqls.stream().filter(sql -> sql.startsWith("UPDATE preguntas")).count());
        assertTrue(sqls.stream().anyMatch(sql -> sql.contains("estado = 'usada'")));
        assertFalse(sqls.stream().anyMatch(sql -> sql.contains("estado_disponibilidad = 'liberada'")));
        assertTrue(indiceUpdatePreguntas(sqls) < indiceInsertCombo(sqls));
        verify(preguntaComboRepository, never()).save(any(PreguntaCombo.class));
    }

    @Test
    void agregarPregunta_padreRecicladoNoVuelveAMarcarUsada() {
        Pregunta p = preguntaNivel5(5L);
        p.setEstadoDisponibilidad(Pregunta.EstadoDisponibilidad.liberada);
        Combo padre = comboBase();
        padre.setPreguntaUsadaId(99L);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(padre));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(p));
        when(preguntaComboRepository.existsById(any())).thenReturn(false);

        java.util.List<String> sqls = new java.util.ArrayList<>();
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            sqls.add(inv.getArgument(0));
            return nativeQuery;
        });

        assertTrue(comboService.agregarPregunta(1L, 5L, 2, 1));
        assertEquals(1, sqls.stream().filter(sql -> sql.startsWith("UPDATE preguntas")).count());
        assertTrue(sqls.stream().anyMatch(sql -> sql.contains("estado_disponibilidad = 'liberada'")));
        assertFalse(sqls.stream().anyMatch(sql -> sql.contains("estado = 'usada'")));
        assertTrue(indiceUpdatePreguntas(sqls) < indiceInsertCombo(sqls));
        verify(preguntaComboRepository, never()).save(any(PreguntaCombo.class));
    }

    @Test
    void agregarPregunta_liberadaAunqueSigaEnJunctionPermite() {
        Pregunta p = preguntaNivel5(5L);
        p.setEstadoDisponibilidad(Pregunta.EstadoDisponibilidad.liberada);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(p));
        when(preguntaService.bloqueaReasignacionPorEnlace(eq(5L), eq(Pregunta.EstadoDisponibilidad.liberada)))
            .thenReturn(false);
        when(preguntaComboRepository.existsById(any())).thenReturn(false);
        when(nativeQuery.executeUpdate()).thenReturn(1);

        assertTrue(comboService.agregarPregunta(1L, 5L, 2, 1));
        verify(entityManager, atLeastOnce()).createNativeQuery(org.mockito.ArgumentMatchers.contains("INSERT INTO combos_preguntas"));
        verify(preguntaComboRepository, never()).save(any(PreguntaCombo.class));
    }

    @Test
    void agregarPregunta_duplicadaEnInsert_mensajeClaro() {
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(preguntaNivel5(5L)));
        when(preguntaComboRepository.existsById(any())).thenReturn(false);
        when(nativeQuery.executeUpdate()).thenReturn(1).thenReturn(1).thenThrow(
            new RuntimeException("could not execute statement",
                new RuntimeException("Duplicate entry '1-5' for key 'PRIMARY'")));

        RuntimeException ex = assertThrows(RuntimeException.class,
            () -> comboService.agregarPregunta(1L, 5L, 2, 1));
        assertTrue(ex.getMessage().contains("ya est"));
    }

    @Test
    void agregarPregunta_hijoReciclajeMarcaPreguntaNuevaSiEsUnica() {
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(preguntaNivel5(5L)));
        when(preguntaComboRepository.existsById(any())).thenReturn(false);
        java.util.List<String> sqls = new java.util.ArrayList<>();
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            sqls.add(sql);
            return nativeQuery;
        });
        when(nativeQuery.getSingleResult()).thenAnswer(inv -> {
            String last = sqls.isEmpty() ? "" : sqls.get(sqls.size() - 1);
            if (last.contains("COUNT(*)") && last.contains("RECICLAJE_PARCIAL_COMBO_HIJO")) {
                return 1L;
            }
            if (last.contains("innodb_lock_wait_timeout")) {
                return 50;
            }
            return 0L;
        });
        when(nativeQuery.getResultList()).thenAnswer(inv -> {
            String last = sqls.isEmpty() ? "" : sqls.get(sqls.size() - 1);
            if (last.contains("PADRE:")) {
                return Collections.singletonList(10L);
            }
            if (last.contains("NOT EXISTS")) {
                return Collections.singletonList(5L);
            }
            return Collections.emptyList();
        });

        assertTrue(comboService.agregarPregunta(1L, 5L, 2, 1));
        assertTrue(sqls.stream().anyMatch(sql ->
            sql.contains("UPDATE combos SET pregunta_nueva_id = ? WHERE id = ?")));
    }

    @Test
    void agregarPregunta_hijoReciclajeConVariasNuevasNoMarca() {
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(preguntaNivel5(5L)));
        when(preguntaComboRepository.existsById(any())).thenReturn(false);
        java.util.List<String> sqls = new java.util.ArrayList<>();
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            sqls.add(inv.getArgument(0));
            return nativeQuery;
        });
        when(nativeQuery.getSingleResult()).thenAnswer(inv -> {
            String last = sqls.isEmpty() ? "" : sqls.get(sqls.size() - 1);
            if (last.contains("COUNT(*)") && last.contains("RECICLAJE_PARCIAL_COMBO_HIJO")) {
                return 1L;
            }
            if (last.contains("innodb_lock_wait_timeout")) {
                return 50;
            }
            return 0L;
        });
        when(nativeQuery.getResultList()).thenAnswer(inv -> {
            String last = sqls.isEmpty() ? "" : sqls.get(sqls.size() - 1);
            if (last.contains("PADRE:")) {
                return Collections.singletonList(10L);
            }
            if (last.contains("NOT EXISTS")) {
                return java.util.Arrays.asList(5L, 6L);
            }
            return Collections.emptyList();
        });

        assertTrue(comboService.agregarPregunta(1L, 5L, 2, 1));
        assertTrue(sqls.stream().anyMatch(sql ->
            sql.contains("UPDATE combos SET pregunta_nueva_id = NULL WHERE id = ?")));
        assertFalse(sqls.stream().anyMatch(sql ->
            sql.contains("UPDATE combos SET pregunta_nueva_id = ? WHERE id = ?")));
    }

    @Test
    void agregarPregunta_comboNormalNoMarcaPreguntaNueva() {
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(preguntaNivel5(5L)));
        when(preguntaComboRepository.existsById(any())).thenReturn(false);
        java.util.List<String> sqls = new java.util.ArrayList<>();
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            sqls.add(inv.getArgument(0));
            return nativeQuery;
        });

        assertTrue(comboService.agregarPregunta(1L, 5L, 2, 1));
        assertFalse(sqls.stream().anyMatch(sql -> sql.contains("pregunta_nueva_id")));
    }

    @Test
    void esComboHijoReciclajeParcial_trueYFalse() {
        when(nativeQuery.getSingleResult()).thenReturn(2L);
        assertTrue(comboService.esComboHijoReciclajeParcial(9L));
        when(nativeQuery.getSingleResult()).thenReturn(0L);
        assertFalse(comboService.esComboHijoReciclajeParcial(9L));
        assertFalse(comboService.esComboHijoReciclajeParcial(null));
    }

    @Test
    void resolverUnicaPreguntaNuevaPostReciclaje_soloSiExactamenteUna() {
        java.util.List<String> sqls = new java.util.ArrayList<>();
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            sqls.add(inv.getArgument(0));
            return nativeQuery;
        });
        when(nativeQuery.getResultList()).thenAnswer(inv -> {
            String last = sqls.isEmpty() ? "" : sqls.get(sqls.size() - 1);
            if (last.contains("PADRE:")) {
                return Collections.singletonList(3L);
            }
            if (last.contains("NOT EXISTS")) {
                return Collections.singletonList(99L);
            }
            return Collections.emptyList();
        });
        assertEquals(99L, comboService.resolverUnicaPreguntaNuevaPostReciclaje(1L));

        when(nativeQuery.getResultList()).thenAnswer(inv -> {
            String last = sqls.isEmpty() ? "" : sqls.get(sqls.size() - 1);
            if (last.contains("PADRE:")) {
                return Collections.singletonList(3L);
            }
            if (last.contains("NOT EXISTS")) {
                return java.util.Arrays.asList(99L, 100L);
            }
            return Collections.emptyList();
        });
        assertNull(comboService.resolverUnicaPreguntaNuevaPostReciclaje(1L));
    }

    @Test
    void agregarPregunta_acortaLockTimeoutSoloDuranteLaEscritura() {
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(preguntaNivel5(5L)));
        when(preguntaComboRepository.existsById(any())).thenReturn(false);
        when(nativeQuery.getSingleResult()).thenReturn(50);
        java.util.List<String> sqls = new java.util.ArrayList<>();
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            sqls.add(inv.getArgument(0));
            return nativeQuery;
        });

        assertTrue(comboService.agregarPregunta(1L, 5L, null, null));

        int acorta = sqls.indexOf("SET SESSION innodb_lock_wait_timeout = 2");
        int restaura = sqls.indexOf("SET SESSION innodb_lock_wait_timeout = 50");
        assertTrue(acorta >= 0 && acorta < indiceUpdatePreguntas(sqls));
        assertTrue(restaura > indiceInsertCombo(sqls));
        assertTrue(sqls.stream().anyMatch(sql ->
            sql.startsWith("INSERT INTO combos_preguntas (pregunta_id, combo_id, factor_multiplicacion) VALUES")));
    }

    @Test
    void agregarPregunta_acortaLockTimeoutAunqueElValorVengaComoTexto() {
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(preguntaNivel5(5L)));
        when(preguntaComboRepository.existsById(any())).thenReturn(false);
        when(nativeQuery.getSingleResult()).thenReturn("50");
        java.util.List<String> sqls = new java.util.ArrayList<>();
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            sqls.add(inv.getArgument(0));
            return nativeQuery;
        });

        assertTrue(comboService.agregarPregunta(1L, 5L, 2, 1));

        int acorta = sqls.indexOf("SET SESSION innodb_lock_wait_timeout = 2");
        int restaura = sqls.indexOf("SET SESSION innodb_lock_wait_timeout = 50");
        assertTrue(acorta >= 0 && acorta < indiceUpdatePreguntas(sqls));
        assertTrue(restaura > indiceInsertCombo(sqls));
        assertEquals(1, sqls.stream().filter(sql -> sql.startsWith("UPDATE preguntas")).count());
    }

    private static int indiceUpdatePreguntas(java.util.List<String> sqls) {
        for (int i = 0; i < sqls.size(); i++) {
            if (sqls.get(i).startsWith("UPDATE preguntas")) {
                return i;
            }
        }
        return -1;
    }

    private static int indiceInsertCombo(java.util.List<String> sqls) {
        for (int i = 0; i < sqls.size(); i++) {
            if (sqls.get(i).startsWith("INSERT INTO combos_preguntas")) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void moverPosicionPregunta_intercambiaConVecino() {
        Combo combo = comboBase();
        Pregunta p1 = preguntaNivel5(10L);
        Pregunta p2 = preguntaNivel5(20L);

        PreguntaCombo pc1 = new PreguntaCombo();
        PreguntaCombo.PreguntaComboId id1 = new PreguntaCombo.PreguntaComboId();
        id1.setComboId(1L);
        id1.setPreguntaId(10L);
        pc1.setId(id1);
        pc1.setPregunta(p1);
        pc1.setCombo(combo);
        pc1.setFactorMultiplicacion("2");
        pc1.setPosicion(1);

        PreguntaCombo pc2 = new PreguntaCombo();
        PreguntaCombo.PreguntaComboId id2 = new PreguntaCombo.PreguntaComboId();
        id2.setComboId(1L);
        id2.setPreguntaId(20L);
        pc2.setId(id2);
        pc2.setPregunta(p2);
        pc2.setCombo(combo);
        pc2.setFactorMultiplicacion("3");
        pc2.setPosicion(2);

        combo.getPreguntas().add(pc1);
        combo.getPreguntas().add(pc2);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(combo));
        when(preguntaComboRepository.save(any(PreguntaCombo.class))).thenAnswer(inv -> inv.getArgument(0));

        assertTrue(comboService.moverPosicionPregunta(1L, 10L, "down"));
        assertEquals(2, pc1.getPosicion());
        assertEquals(1, pc2.getPosicion());
    }

    @Test
    void moverPosicionPregunta_mueveASlotVacio() {
        Combo combo = comboBase();
        Pregunta p1 = preguntaNivel5(10L);

        PreguntaCombo pc1 = new PreguntaCombo();
        PreguntaCombo.PreguntaComboId id1 = new PreguntaCombo.PreguntaComboId();
        id1.setComboId(1L);
        id1.setPreguntaId(10L);
        pc1.setId(id1);
        pc1.setPregunta(p1);
        pc1.setCombo(combo);
        pc1.setFactorMultiplicacion("2");
        pc1.setPosicion(1);

        combo.getPreguntas().add(pc1);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(combo));
        when(preguntaComboRepository.save(any(PreguntaCombo.class))).thenAnswer(inv -> inv.getArgument(0));

        assertTrue(comboService.moverPosicionPregunta(1L, 10L, "down"));
        assertEquals(2, pc1.getPosicion());
    }

    @Test
    void moverPosicionPregunta_fueraDeRango() {
        Combo combo = comboBase();
        Pregunta p1 = preguntaNivel5(10L);

        PreguntaCombo pc1 = new PreguntaCombo();
        PreguntaCombo.PreguntaComboId id1 = new PreguntaCombo.PreguntaComboId();
        id1.setComboId(1L);
        id1.setPreguntaId(10L);
        pc1.setId(id1);
        pc1.setPregunta(p1);
        pc1.setCombo(combo);
        pc1.setFactorMultiplicacion("2");
        pc1.setPosicion(1);

        combo.getPreguntas().add(pc1);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(combo));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> comboService.moverPosicionPregunta(1L, 10L, "up"));
        assertTrue(ex.getMessage().contains("1-3"));
    }

    @Test
    void quitarPregunta_entidadesFaltantes() {
        when(comboRepository.findById(1L)).thenReturn(Optional.empty());
        assertFalse(comboService.quitarPregunta(1L, 5L));
    }

    @Test
    void quitarPregunta_okYLibera() {
        Pregunta p = preguntaNivel5(5L);
        p.setEstadoDisponibilidad(Pregunta.EstadoDisponibilidad.usada);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(p));
        when(nativeQuery.executeUpdate()).thenReturn(1);
        when(typedQuery.getSingleResult()).thenReturn(0L);

        assertTrue(comboService.quitarPregunta(1L, 5L));
        verify(entityManager, atLeastOnce()).createNativeQuery(
            org.mockito.ArgumentMatchers.contains("DELETE FROM combos_preguntas"));
    }

    @Test
    void eliminar_noExiste() {
        when(comboRepository.findById(1L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> comboService.eliminar(1L));
    }

    @Test
    void eliminar_adjudicado() {
        Combo c = comboBase();
        c.setEstado(EstadoCombo.adjudicado);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(c));
        assertThrows(IllegalArgumentException.class, () -> comboService.eliminar(1L));
    }

    @Test
    void eliminar_grabado() {
        Combo c = comboBase();
        c.setEstado(EstadoCombo.grabado);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(c));
        assertThrows(IllegalArgumentException.class, () -> comboService.eliminar(1L));
    }

    @Test
    void eliminar_conConcursantes() {
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(typedQuery.getSingleResult()).thenReturn(1L);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> comboService.eliminar(1L));
        assertTrue(ex.getMessage().contains("concursante"));
    }

    @Test
    void eliminar_conJornadas() {
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));
        when(typedQuery.getSingleResult()).thenReturn(0L, 2L);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> comboService.eliminar(1L));
        assertTrue(ex.getMessage().contains("jornada"));
    }

    @Test
    void eliminar_ok() {
        Combo c = comboBase();
        Pregunta p = preguntaNivel5(8L);
        PreguntaCombo pc = new PreguntaCombo();
        pc.setPregunta(p);
        c.setPreguntas(new HashSet<>(Collections.singletonList(pc)));
        when(comboRepository.findById(1L)).thenReturn(Optional.of(c));
        Map<String, Object> filaCp = new HashMap<>();
        filaCp.put("combo_id", 1L);
        filaCp.put("pregunta_id", 8L);
        when(undoService.snapshotFilas(eq("combos_preguntas"), eq("combo_id"), eq(1L)))
            .thenReturn(Collections.singletonList(filaCp));

        comboService.eliminar(1L);

        verify(nativeQuery, atLeastOnce()).executeUpdate();
        verify(entityManager, atLeastOnce()).createNativeQuery(org.mockito.ArgumentMatchers.contains("DELETE FROM combos_preguntas"));
        verify(comboRepository).deleteById(1L);
        verify(preguntaService).liberarSiQuedanSinAsignacion(Collections.singletonList(8L));
        verify(undoService).registrar(eq("eliminar_combo"), anyString(), any());
    }

    @Test
    void eliminar_comboDerivado_conservaMarcasPadreYliberaSobrantes() {
        Combo hijo = comboBase();
        hijo.setId(9L);
        hijo.setEstado(EstadoCombo.borrador);
        Pregunta p = preguntaNivel5(77L);
        PreguntaCombo pc = new PreguntaCombo();
        pc.setPregunta(p);
        hijo.setPreguntas(new HashSet<>(Collections.singletonList(pc)));
        when(comboRepository.findById(9L)).thenReturn(Optional.of(hijo));
        Combo padre = comboBase();
        padre.setId(3L);
        padre.setPreguntaUsadaId(10L);
        when(comboRepository.findById(3L)).thenReturn(Optional.of(padre));
        Map<String, Object> filaCp = new HashMap<>();
        filaCp.put("combo_id", 9L);
        filaCp.put("pregunta_id", 77L);
        when(undoService.snapshotFilas(eq("combos_preguntas"), eq("combo_id"), eq(9L)))
            .thenReturn(Collections.singletonList(filaCp));
        when(nativeQuery.getResultList())
            .thenReturn(Collections.singletonList("RECICLAJE_PARCIAL_COMBO_HIJO;PADRE:3"))
            .thenReturn(Collections.emptyList());
        when(nativeQuery.getSingleResult()).thenReturn(1L);
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            if (sql.startsWith("DELETE FROM combos_preguntas")) {
                assertTrue(hijo.getPreguntas() == null || hijo.getPreguntas().isEmpty(),
                    "la colección debe vaciarse antes del DELETE nativo");
            }
            return nativeQuery;
        });

        comboService.eliminar(9L);

        verify(preguntaService).liberarSiSoloQuedanEnCombo(Collections.singletonList(77L), 3L, 9L);
        verify(entityManager, never()).createNativeQuery(org.mockito.ArgumentMatchers.contains(
            "pregunta_usada_id = NULL"));
        assertEquals(10L, padre.getPreguntaUsadaId());
        verify(comboRepository).deleteById(9L);
    }

    @Test
    void estaAsignadoAJornada_falseYtrue() {
        when(typedQuery.getSingleResult()).thenReturn(0L);
        assertFalse(comboService.estaAsignadoAJornada(1L));
        when(typedQuery.getSingleResult()).thenReturn(3L);
        assertTrue(comboService.estaAsignadoAJornada(1L));
    }

    @Test
    void contarPreguntasCombo_noExisteOVacio() {
        when(comboRepository.findById(1L)).thenReturn(Optional.empty());
        assertEquals(0, comboService.contarPreguntasCombo(1L));

        Combo c = comboBase();
        c.setPreguntas(null);
        when(comboRepository.findById(2L)).thenReturn(Optional.of(c));
        assertEquals(0, comboService.contarPreguntasCombo(2L));
    }

    @Test
    void contarPreguntasCombo_conPreguntas() {
        Combo c = comboBase();
        PreguntaCombo pc = new PreguntaCombo();
        c.setPreguntas(new HashSet<>(Collections.singletonList(pc)));
        when(comboRepository.findById(1L)).thenReturn(Optional.of(c));
        assertEquals(1, comboService.contarPreguntasCombo(1L));
    }

    @Test
    void obtenerComboConSlots_omitePreguntaNula() {
        Combo c = comboBase();
        PreguntaCombo huerfana = new PreguntaCombo();
        huerfana.setPosicion(1);
        PreguntaCombo valida = new PreguntaCombo();
        valida.setPosicion(2);
        valida.setFactorMultiplicacion("X3");
        valida.setPregunta(preguntaNivel5(7L));
        c.setPreguntas(new HashSet<>(List.of(huerfana, valida)));
        when(typedQuery.getResultList()).thenReturn(Collections.singletonList(c));

        Map<String, Object> dto = comboService.obtenerComboConSlots(1L);

        assertNotNull(dto);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> preguntas = (List<Map<String, Object>>) dto.get("preguntas");
        assertEquals(3, preguntas.size());
        long ocupadas = preguntas.stream().filter(p -> p.get("pregunta") != null).count();
        assertEquals(1, ocupadas);
    }

    @Test
    void crearComboDesdeDTO_ok() {
        CrearComboDTO dto = new CrearComboDTO();
        dto.setTipo("P");
        dto.setTematica("Cine");
        dto.setEstado("borrador");
        CrearComboDTO.PreguntaMultiplicadoraDTO pm = new CrearComboDTO.PreguntaMultiplicadoraDTO();
        pm.setId(5L);
        pm.setFactor("X2");
        dto.setPreguntasMultiplicadoras(Collections.singletonList(pm));

        Pregunta p = preguntaNivel5(5L);
        when(preguntaRepository.findAllById(any())).thenReturn(Collections.singletonList(p));
        when(preguntaRepository.findById(5L)).thenReturn(Optional.of(p));
        when(nativeQuery.executeUpdate()).thenReturn(1);
        when(comboRepository.findById(1L)).thenReturn(Optional.of(comboBase()));

        Combo result = comboService.crearComboDesdeDTO(dto, usuarioMinimo());

        assertNotNull(result);
        verify(preguntaComboRepository).save(any(PreguntaCombo.class));
    }

    @Test
    void crearComboDesdeDTO_preguntaNoEncontrada() {
        CrearComboDTO dto = new CrearComboDTO();
        dto.setTipo("A");
        CrearComboDTO.PreguntaMultiplicadoraDTO pm = new CrearComboDTO.PreguntaMultiplicadoraDTO();
        pm.setId(99L);
        pm.setFactor("X");
        dto.setPreguntasMultiplicadoras(Collections.singletonList(pm));
        when(preguntaRepository.findAllById(any())).thenReturn(Collections.emptyList());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> comboService.crearComboDesdeDTO(dto, usuarioMinimo()));
        assertTrue(ex.getMessage().contains("no fueron encontradas") || ex.getMessage().contains("faltantes"));
    }
}
