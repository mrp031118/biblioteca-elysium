package com.biblioteca.web.dto;

import java.math.BigDecimal;

/**
 * Tarjetas superiores de la pantalla de multas.
 * montoPendiente = lo que se puede cobrar hoy (multas de libros ya devueltos).
 * montoEnCurso   = lo que van acumulando los libros vencidos que aún no se devuelven (todavía no se cobra).
 */
public record ResumenMultasDto(BigDecimal recaudadoTurno, int pendientes, BigDecimal montoPendiente, int bloqueadas,
                               BigDecimal montoEnCurso) {
}
