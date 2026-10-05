package com.biblioteca.web.dto;

import java.util.List;
 
/**
 * Datos de la recepcionista que inició sesión.
 * turnoNombre y turnoHasta salen de asignacion_turno + turno.
 * enTurno: true si la hora actual está dentro de su turno de hoy.
 */
public record RecepcionistaDto(
        String nombreCompleto,
        String primerNombre,
        String iniciales,
        List<String> roles,
        String turnoNombre,
        String turnoHasta,
        boolean enTurno) {
}