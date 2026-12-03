package com.lsnls.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comparaciones por {@code name()} (no por identidad) para tolerar
 * Spring DevTools RestartClassLoader en {@code mvn spring-boot:run}.
 */
class PreguntaEstadoEnumTest {

    @Test
    void estadoPregunta_helpersPorNombre() {
        assertTrue(Pregunta.EstadoPregunta.verificada.esVerificada());
        assertTrue(Pregunta.EstadoPregunta.verificada.permiteAsignacionAGrupo());
        assertFalse(Pregunta.EstadoPregunta.verificada.esAprobada());

        assertTrue(Pregunta.EstadoPregunta.aprobada.esAprobada());
        assertTrue(Pregunta.EstadoPregunta.aprobada.permiteAsignacionAGrupo());
        assertFalse(Pregunta.EstadoPregunta.aprobada.esVerificada());

        assertFalse(Pregunta.EstadoPregunta.borrador.permiteAsignacionAGrupo());
        assertFalse(Pregunta.EstadoPregunta.usada.permiteAsignacionAGrupo());
        assertFalse(Pregunta.EstadoPregunta.para_aprobar.permiteAsignacionAGrupo());
        assertTrue(Pregunta.EstadoPregunta.verificada.es("verificada"));
        assertFalse(Pregunta.EstadoPregunta.verificada.es("VERIFICADA"));
    }

    @Test
    void estadoDisponibilidad_helpersPorNombre() {
        assertTrue(Pregunta.EstadoDisponibilidad.disponible.permiteReasignacion());
        assertTrue(Pregunta.EstadoDisponibilidad.liberada.permiteReasignacion());
        assertTrue(Pregunta.EstadoDisponibilidad.liberada.esLiberada());
        assertFalse(Pregunta.EstadoDisponibilidad.usada.permiteReasignacion());
        assertTrue(Pregunta.EstadoDisponibilidad.usada.esUsada());
        assertTrue(Pregunta.EstadoDisponibilidad.descartada.esDescartada());
        assertFalse(Pregunta.EstadoDisponibilidad.descartada.permiteReasignacion());
    }
}
