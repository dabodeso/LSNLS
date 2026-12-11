package com.lsnls.dto;

import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class JornadaDTO {
    private Long id;
    private Long version;
    private String nombre;
    private LocalDate fechaJornada;
    private String lugar;
    private String estado;
    private Long creacionUsuarioId;
    private String creacionUsuarioNombre;
    private LocalDateTime fechaCreacion;
    private String notas;
    private List<Long> cuestionarioIds;
    private List<Long> comboIds;
    
    // Para mostrar información detallada
    private List<CuestionarioResumenDTO> cuestionarios;
    private List<ComboResumenDTO> combos;
    
    @Data
    public static class CuestionarioResumenDTO {
        private Long id;
        private String nivel;
        private String estado;
        private String tematica;
        private String notasDireccion;
        private Integer totalPreguntas;
        private boolean reutilizado;
        private boolean asignadoAConcursante;
        /** Número de concursante (no el id) si el cuestionario está asignado. */
        private Integer numeroConcursante;
    }
    
    @Data
    public static class ComboResumenDTO {
        private Long id;
        private String nivel;
        private String estado;
        private String tipo;
        private String tematica;
        private String notasDireccion;
        private Integer totalPreguntas;
        private boolean reutilizado;
        private boolean asignadoAConcursante;
        /** Número de concursante (no el id) si el combo está asignado. */
        private Integer numeroConcursante;
        private String multiplicadorMaximo;
        private Long preguntaUsadaId;
    }
} 