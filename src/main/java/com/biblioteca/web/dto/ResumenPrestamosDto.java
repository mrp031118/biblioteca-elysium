package com.biblioteca.web.dto;

/** Tarjetas superiores de la pantalla "Préstamos" (consulta de recepción). */
public record ResumenPrestamosDto(int abiertos, int vencidos, int porVencer, int devueltosHoy) {
}
