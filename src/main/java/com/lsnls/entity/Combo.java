package com.lsnls.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonFormat;
import javax.persistence.*;
import lombok.NoArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
import java.util.Set;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "combos")
public class Combo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private Long version;

    @ManyToOne
    @JoinColumn(name = "creacion_usuario_id", nullable = false)
    @JsonIgnoreProperties({"preguntasCreadas", "preguntasVerificadas", "cuestionariosCreados", "combosCreados"})
    private Usuario creacionUsuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NivelCombo nivel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoCombo estado = EstadoCombo.borrador;

    @Enumerated(EnumType.STRING)
    @Column(length = 1)
    private TipoCombo tipo;

    @Column(name = "tematica")
    private String tematica;

    @Column(name = "notas_direccion", columnDefinition = "TEXT")
    private String notasDireccion;

    /** Pregunta usada al reciclar este combo parcialmente (el original conserva las 3). */
    @Column(name = "pregunta_usada_id")
    private Long preguntaUsadaId;

    /**
     * Pregunta añadida tras un reciclaje parcial en el combo hijo (completa las 2 sobrantes).
     * Se resalta en verde en la UI de combos.
     */
    @Column(name = "pregunta_nueva_id")
    private Long preguntaNuevaId;

    @Column(name = "fecha_creacion")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime fechaCreacion;

    @OneToMany(mappedBy = "combo", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnoreProperties("combo")
    private Set<PreguntaCombo> preguntas;

    // Enums
    public enum NivelCombo {
        _5LS, _5NLS, NORMAL
    }

    public enum EstadoCombo {
        borrador, revisar, corregir, aprobado, adjudicado, grabado, reaprovechado, liberado
    }

    public enum TipoCombo {
        P, // Premio
        A, // Asequible 
        D, // Difícil
        R  // Rescate
    }

    // Métodos equals y hashCode que evitan el bucle infinito
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Combo that = (Combo) o;
        return id != null && id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return id != null ? id.hashCode() : 0;
    }
} 