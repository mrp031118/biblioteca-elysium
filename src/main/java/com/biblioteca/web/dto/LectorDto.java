package com.biblioteca.web.dto;

import java.util.List;
 
/**
 * Datos del lector que inició sesión.
 * estado: ACTIVO, BLOQUEADO o BLOQUEADO_PERMANENTE (igual que usuario.estado).
 */
public record LectorDto(
        String nombreCompleto,
        String primerNombre,
        String iniciales,
        String numeroLector,
        String miembroDesde,
        String estado,
        String codigoQr,
        List<String> roles) {
}