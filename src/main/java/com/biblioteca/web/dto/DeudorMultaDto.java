package com.biblioteca.web.dto;

import java.math.BigDecimal;

/** Fila de la lista general de lectores con multas pendientes. */
public record DeudorMultaDto(Long lectorId, String lector, String numeroLector, String dni,
                             boolean bloqueado, int cantidad, BigDecimal total, int maxDias) {
}