package com.biblioteca.web.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Reserva de un libro agotado (cola de espera). */
@Entity
@Table(name = "reserva")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Reserva {

    public enum Estado { EN_COLA, DISPONIBLE, CANCELADA, COMPLETADA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "libro_id", nullable = false)
    private Libro libro;

    @Column(nullable = false)
    private LocalDateTime fechaReserva;

    @Column(nullable = false)
    private int posicion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Estado estado = Estado.EN_COLA;

    @Column(nullable = true)
    private LocalDateTime fechaVence;

    /** Estas columnas tienen DEFAULT en la base de datos; aquí se completan al guardar. */
    @PrePersist
    void antesDeGuardar() {
        if (fechaReserva == null) {
            fechaReserva = LocalDateTime.now();
        }
    }

}
