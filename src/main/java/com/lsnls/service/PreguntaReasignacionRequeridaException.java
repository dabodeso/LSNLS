package com.lsnls.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * La pregunta sigue enlazada a otros combos/cuestionarios.
 * El cliente debe confirmar y reintentar con {@code reasignar=true}.
 */
public class PreguntaReasignacionRequeridaException extends RuntimeException {

    private final Long preguntaId;
    private final List<Map<String, Object>> asignaciones;

    public PreguntaReasignacionRequeridaException(Long preguntaId, List<Map<String, Object>> asignaciones, String message) {
        super(message);
        this.preguntaId = preguntaId;
        this.asignaciones = asignaciones != null
            ? Collections.unmodifiableList(new ArrayList<>(asignaciones))
            : Collections.emptyList();
    }

    public Long getPreguntaId() {
        return preguntaId;
    }

    public List<Map<String, Object>> getAsignaciones() {
        return asignaciones;
    }
}
