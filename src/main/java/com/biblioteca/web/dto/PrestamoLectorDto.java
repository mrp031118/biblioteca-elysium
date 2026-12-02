package com.biblioteca.web.dto;

import java.math.BigDecimal;
 
/**
 * Un préstamo abierto del lector (prestamo.estado ACTIVO o VENCIDO).
 * estado: EN_PLAZO, PROXIMO (vence pronto) o VENCIDO.
 * multa: lo acumulado hasta hoy (S/ 4 por día de retraso).
 * NUEVO: fechaPrestamoTexto (prestamo.fecha_prestamo).
 */
public record PrestamoLectorDto(
        Long id,
        String titulo,
        String autor,
        String portada,
        String fechaPrestamoTexto,
        String fechaLimiteTexto,
        long diasRestantes,
        String estado,
        BigDecimal multa,
        String imagen) {     // foto real de la portada (libro.portada_url)
}
