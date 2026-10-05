package com.biblioteca.web.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Resultado de revisar una devolución antes de confirmarla (lo que muestra la ventana emergente).
 * controles: solo trae errores cuando no se puede devolver (no existe, ya devuelto, varias copias).
 * bloqueoTexto: null si el retraso no llega a 3 días.
 * reservaLector: primer lector de la cola de ese título (null si nadie espera).
 */
public record VerificacionDevolucionDto(
        LectorVentanillaDto lector,
        EjemplarVentanillaDto ejemplar,
        List<ControlDto> controles,
        boolean valido,
        String fechaPrestamoTexto,
        String fechaLimiteTexto,
        int diasRetraso,
        BigDecimal multa,
        String bloqueoTexto,
        String reservaLector,
        int reservasEnCola,
        String ubicacionSugerida) {
}