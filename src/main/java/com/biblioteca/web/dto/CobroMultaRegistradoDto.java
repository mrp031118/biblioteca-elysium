package com.biblioteca.web.dto;

import java.math.BigDecimal;

/** Resultado de un cobro, para el aviso verde. aviso es opcional (p. ej. bloqueo administrativo que sigue vigente). */
public record CobroMultaRegistradoDto(String lector, String numeroLector, BigDecimal monto, int cantidad,
                                      boolean desbloqueada, String cobradoPor, String cobradoEnTexto, String aviso) {
}