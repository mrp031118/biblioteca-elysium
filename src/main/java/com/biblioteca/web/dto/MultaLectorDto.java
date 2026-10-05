package com.biblioteca.web.dto;

import java.math.BigDecimal;
 
/**
 * Una multa del lector.
 * estado: EN_CURSO (libro aún sin devolver, sigue subiendo S/ 4 por día),
 *         PENDIENTE (tabla multa, sin pagar) o PAGADA (tabla multa, con fecha_pago).
 */
public record MultaLectorDto(
        Long id,
        String titulo,
        String autor,
        String fechaLimiteTexto,
        int diasRetraso,
        BigDecimal monto,
        String estado,
        String fechaPagoTexto) {
}
 
