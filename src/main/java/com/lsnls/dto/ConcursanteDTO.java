package com.lsnls.dto;

import lombok.Data;
import java.time.LocalDate;
import java.math.BigDecimal;

@Data
public class ConcursanteDTO {
    private Long id;
    private Long version;
    private Integer numeroConcursante;
    
    // Relación con jornada
    private Long jornadaId;
    private String jornadaNombre;
    
    private LocalDate diaGrabacion;
    private String lugar;
    private String nombre;
    private String edad;
    private String ocupacion;
    private String redesSociales;
    private Long cuestionarioId;
    private Long comboId;
    private Boolean comboReciclado; // Indica si el combo ha sido reciclado
    private String xusoker;
    private String factorX;
    private Integer resultado;
    private String notasGrabacion;
    private String guionista;
    private String valoracionGuionista;
    private String estado;
    private String momentosDestacados;
    private String duracion; // formato MM:SS
    private String duracionDireccion; // formato MM:SS
    private String duracionFinal; // formato MM:SS
    private String valoracionFinal;
    private Integer numeroPrograma;
    private Integer ordenEscaleta;
    private String bonico;
    
    // Nuevos campos para la vista de programas
    private BigDecimal premio;
    private String foto;
    private String creditosEspeciales;

    /** REC por pregunta (Excel jornada completada). */
    private String recP1;
    private String recP2;
    private String recP3;
    private String recP4;
    private String recP5;
} 