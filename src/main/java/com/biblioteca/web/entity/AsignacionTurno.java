package com.biblioteca.web.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** Qué recepcionista trabaja en qué turno y en qué día. */
@Entity
@Table(name = "asignacion_turno")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AsignacionTurno {

    public enum Dia { LUNES, MARTES, MIERCOLES, JUEVES, VIERNES, SABADO, DOMINGO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turno_id", nullable = false)
    private Turno turno;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Dia diaSemana;

    @Column(nullable = false)
    private LocalDate fechaInicio;

    @Column(nullable = true)
    private LocalDate fechaFin;

    /** Estas columnas tienen DEFAULT en la base de datos; aquí se completan al guardar. */
    @PrePersist
    void antesDeGuardar() {
        if (fechaInicio == null) {
            fechaInicio = LocalDate.now();
        }
    }

}
