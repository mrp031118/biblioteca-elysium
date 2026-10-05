package com.biblioteca.web.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Préstamo de un ejemplar a un lector. */
@Entity
@Table(name = "prestamo")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Prestamo {

    public enum Estado { ACTIVO, DEVUELTO, VENCIDO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ejemplar_id", nullable = false)
    private Ejemplar ejemplar;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entregado_por", nullable = false)
    private Usuario entregadoPor;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "recibido_por", nullable = true)
    private Usuario recibidoPor;

    @Column(nullable = false)
    private LocalDate fechaPrestamo;

    @Column(nullable = false)
    private LocalDate fechaLimite;

    @Column(nullable = true)
    private LocalDate fechaDevolucion;

    @Column(nullable = false)
    private LocalDateTime creadoEn;

    @Column(nullable = true)
    private LocalDateTime devueltoEn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Estado estado = Estado.ACTIVO;

    /** Estas columnas tienen DEFAULT en la base de datos; aquí se completan al guardar. */
    @PrePersist
    void antesDeGuardar() {
        if (fechaPrestamo == null) {
            fechaPrestamo = LocalDate.now();
        }
        if (creadoEn == null) {
            creadoEn = LocalDateTime.now();
        }
    }

}
