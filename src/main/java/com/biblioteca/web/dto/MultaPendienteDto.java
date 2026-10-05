package com.biblioteca.web.dto;

import java.math.BigDecimal;

/** Una multa (pendiente o cobrada) con el préstamo que la originó. cobradoPor/cobradoEnTexto solo vienen en las cobradas. */
public record MultaPendienteDto(Long id, String titulo, String autor, String codigoEjemplar,
                                String vencimientoTexto, String devolucionTexto, int diasRetraso,
                                BigDecimal monto, String cobradoPor, String cobradoEnTexto) {
}