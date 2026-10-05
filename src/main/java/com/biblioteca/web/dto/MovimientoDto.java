package com.biblioteca.web.dto;

/**
 * Una línea de "Actividad de ventanilla".
 * tipo: PRESTAMO, DEVOLUCION, EJEMPLAR o MULTA.
 * por: la recepcionista que hizo la operación (auditoría).
 */
public record MovimientoDto(
        String tipo,
        String titulo,
        String detalle,
        String hace,
        String por) {
}
 