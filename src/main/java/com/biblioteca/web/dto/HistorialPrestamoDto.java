package com.biblioteca.web.dto;

import java.math.BigDecimal;
 
/**
 * Un préstamo ya devuelto (prestamo.estado = DEVUELTO).
 * diasRetraso y multa salen de la tabla multa (0 si no hubo retraso).
 * estadoMulta: PENDIENTE, PAGADA o null (sin multa).
 */
public record HistorialPrestamoDto(
        Long id,
        String titulo,
        String autor,
        String fechaDevolucionTexto,
        int diasRetraso,
        BigDecimal multa,
        String estadoMulta) {
}
