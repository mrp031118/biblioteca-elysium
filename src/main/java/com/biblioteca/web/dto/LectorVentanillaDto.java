package com.biblioteca.web.dto;

import java.math.BigDecimal;

/**
 * Lector tal como lo ve la recepcionista al registrar un préstamo.
 * estado: ACTIVO, BLOQUEADO, BLOQUEADO_PERMANENTE o INACTIVO (igual que usuario.estado).
 */
public record LectorVentanillaDto(
        Long id,
        String nombreCompleto,
        String iniciales,
        String numeroLector,
        String dni,
        String estado,
        int prestamosActivos,
        BigDecimal multasPendientes) {
}