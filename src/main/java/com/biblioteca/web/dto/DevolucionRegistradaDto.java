package com.biblioteca.web.dto;

import java.math.BigDecimal;

/**
 * Lo que se le muestra a la recepcionista después de registrar una devolución.
 * destino: qué hacer ahora con el ejemplar (apartarlo para una reserva, guardarlo en su estante o mandarlo a revisión).
 */
public record DevolucionRegistradaDto(
        String titulo,
        String lector,
        String codigoBarras,
        int diasRetraso,
        BigDecimal multa,
        String bloqueoTexto,
        String destino,
        boolean danado) {
}