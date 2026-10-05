package com.biblioteca.web.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Una copia física de un libro, con su propio código de barras. */
@Entity
@Table(name = "ejemplar")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Ejemplar {

    public enum Estado { DISPONIBLE, PRESTADO, DANADO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "libro_id", nullable = false)
    private Libro libro;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ubicacion_id", nullable = false)
    private Ubicacion ubicacion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registrado_por", nullable = false)
    private Usuario registradoPor;

    @Column(nullable = false)
    private LocalDateTime fechaIngreso;

    @Column(nullable = false, length = 30)
    private String codigoBarras;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Estado estado = Estado.DISPONIBLE;

    /** Estas columnas tienen DEFAULT en la base de datos; aquí se completan al guardar. */
    @PrePersist
    void antesDeGuardar() {
        if (fechaIngreso == null) {
            fechaIngreso = LocalDateTime.now();
        }
    }

}
