package com.biblioteca.web.dto;

import java.math.BigDecimal;

/** Tarjetas superiores de la pantalla de multas. */
public record ResumenMultasDto(BigDecimal recaudadoTurno, int pendientes, BigDecimal montoPendiente, int bloqueadas) {
}