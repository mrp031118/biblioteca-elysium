package com.biblioteca.web.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Multa por retraso en la devolución (S/ 4 por día). */
@Entity
@Table(name = "multa")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Multa {

    public enum Estado { PENDIENTE, PAGADA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prestamo_id", nullable = false, unique = true)
    private Prestamo prestamo;

    @Column(nullable = false)
    private int diasRetraso;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal monto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Estado estado = Estado.PENDIENTE;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "cobrado_por", nullable = true)
    private Usuario cobradoPor;

    @Column(nullable = true)
    private LocalDateTime cobradoEn;

}
