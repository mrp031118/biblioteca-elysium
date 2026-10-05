package com.biblioteca.web.dto;

/** Resumen que se muestra cuando el préstamo ya quedó registrado. */
public record PrestamoRegistradoDto(
        String titulo,
        String lector,
        String codigoBarras,
        String fechaLimiteTexto) {
}