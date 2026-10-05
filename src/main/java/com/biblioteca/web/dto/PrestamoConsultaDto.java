package com.biblioteca.web.dto;

/** Préstamo abierto de un lector. estado: ACTIVO | VENCIDO. */
public record PrestamoConsultaDto(String titulo, String autor, String codigoEjemplar, String prestamoTexto,
                                  String limiteTexto, String estado, int diasRetraso) {
}