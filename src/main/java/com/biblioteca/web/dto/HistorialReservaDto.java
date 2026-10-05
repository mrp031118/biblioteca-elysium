package com.biblioteca.web.dto;

/**
 * Una reserva ya cerrada. estado: COMPLETADA o CANCELADA.
 */
public record HistorialReservaDto(
        Long id,
        String titulo,
        String autor,
        String fechaReservaTexto,
        String estado) {
}