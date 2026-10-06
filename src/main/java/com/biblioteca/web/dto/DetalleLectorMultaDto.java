package com.biblioteca.web.dto;

import java.math.BigDecimal;
import java.util.List;

/** Ficha del lector encontrado: estado de la cuenta, deuda por cobrar, multas en curso e historial reciente. */
public record DetalleLectorMultaDto(Long id, String nombre, String numeroLector, String dni,
                                    boolean bloqueado, boolean bloqueadoPorMulta,
                                    BigDecimal totalDeuda,
                                    List<MultaPendienteDto> pendientes, List<MultaPendienteDto> historial,
                                    List<MultaPendienteDto> enCurso) {

    /**
     * enCurso = libros vencidos que el lector TODAVÍA NO DEVUELVE. Su multa sigue subiendo S/ 4 por día,
     * por eso aún no se puede cobrar: se cierra (y pasa a "pendientes") cuando devuelva el libro.
     */
    public BigDecimal totalEnCurso() {
        return enCurso.stream().map(MultaPendienteDto::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }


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