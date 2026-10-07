package com.biblioteca.web.dto;

import java.math.BigDecimal;

/**
 * Una fila de la pantalla "Préstamos" (consulta de recepción).
 * estado: EN_PLAZO | POR_VENCER (vence en 2 días o menos) | VENCIDO | DEVUELTO.
 * dias:   días que faltan para la fecha límite (EN_PLAZO, POR_VENCER) o días de retraso (VENCIDO, DEVUELTO).
 * multa:  lo acumulado hasta hoy (VENCIDO) o la multa que quedó registrada al devolver (DEVUELTO).
 */
public record PrestamoListaDto(Long id, String titulo, String codigoEjemplar,
                               Long lectorId, String lector, String numeroLector, String dni,
                               String prestamoTexto, String limiteTexto, String devolucionTexto,
                               String estado, int dias, BigDecimal multa, String atendidoPor) {

    public boolean abierto() {
        return !"DEVUELTO".equals(estado);
    }

    public boolean tieneMulta() {
        return multa != null && multa.signum() > 0;
    }
}
