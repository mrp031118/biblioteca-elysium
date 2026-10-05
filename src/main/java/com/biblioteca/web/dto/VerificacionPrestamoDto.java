package com.biblioteca.web.dto;

import java.util.List;

/**
 * Resultado de revisar un préstamo antes de confirmarlo.
 * lector y ejemplar pueden ser null si no se encontraron.
 * valido: true solo si no hay ningún ERROR.
 */
public record VerificacionPrestamoDto(
        LectorVentanillaDto lector,
        EjemplarVentanillaDto ejemplar,
        List<ControlDto> controles,
        boolean valido,
        int plazoDias,
        String fechaLimiteTexto,
        boolean completaReserva) {
}