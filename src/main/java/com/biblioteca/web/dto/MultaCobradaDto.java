package com.biblioteca.web.dto;

import java.math.BigDecimal;

/** Una multa ya cobrada, para la sección "Cobradas" de la pantalla de multas (quién pagó, qué libro, quién cobró y cuándo). */
public record MultaCobradaDto(String lector, String numeroLector, String titulo, int diasRetraso, BigDecimal monto,
                              String cobradoPor, String cobradoEnTexto) {
}
