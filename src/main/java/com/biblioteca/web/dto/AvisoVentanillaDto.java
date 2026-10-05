package com.biblioteca.web.dto;

/**
 * Un aviso para la recepcionista.
 * tipo: RESERVA, BLOQUEO, DEVOLUCIONES o MULTAS.
 * enlaceTexto y enlaceUrl pueden ser null si el aviso no lleva botón.
 */
public record AvisoVentanillaDto(
        String tipo,
        String titulo,
        String texto,
        String enlaceTexto,
        String enlaceUrl) {
}
