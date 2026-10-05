package com.biblioteca.web.dto;

import java.math.BigDecimal;
 
/** Números del panel de control de la recepcionista (todos son del día de hoy). */
public record ResumenVentanillaDto(
        int prestamosHoy,
        int prestamosAyer,
        int devolucionesHoy,
        int vencenHoy,                 // préstamos cuya fecha límite es hoy y siguen sin devolver
        int reservasPorRecoger,        // reservas en estado DISPONIBLE
        int reservasVencenHoy,
        int multasPendientes,          // cantidad de multas en estado PENDIENTE
        BigDecimal montoMultas,        // suma de esas multas
        int ejemplaresDisponibles,
        int ejemplaresTotal) {
 
    /** Texto para la tarjeta "Préstamos de hoy": +6 respecto a ayer, -2 respecto a ayer, etc. */
    public String comparacionAyer() {
        int diferencia = prestamosHoy - prestamosAyer;
        if (diferencia > 0) return "+" + diferencia + " respecto a ayer";
        if (diferencia < 0) return diferencia + " respecto a ayer";
        return "Igual que ayer";
    }
}