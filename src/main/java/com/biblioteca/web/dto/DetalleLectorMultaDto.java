package com.biblioteca.web.dto;

import java.math.BigDecimal;
import java.util.List;

/** Ficha del lector encontrado: estado de la cuenta, deuda total, multas pendientes e historial reciente. */
public record DetalleLectorMultaDto(Long id, String nombre, String numeroLector, String dni,
                                    boolean bloqueado, boolean bloqueadoPorMulta,
                                    BigDecimal totalDeuda,
                                    List<MultaPendienteDto> pendientes, List<MultaPendienteDto> historial) {

    public boolean tieneDeuda() {
        return !pendientes.isEmpty();
    }

    public String iniciales() {
        String[] p = nombre.trim().split("\\s+");
        String a = p[0].substring(0, 1);
        String b = p.length > 1 ? p[p.length - 1].substring(0, 1) : "";
        return (a + b).toUpperCase();
    }
}