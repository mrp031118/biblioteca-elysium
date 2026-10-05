package com.biblioteca.web.dto;

import java.math.BigDecimal;
import java.util.List;

/** Lector en la pantalla Lectores. estado: ACTIVO | BLOQUEADO | BLOQUEADO_PERMANENTE | INACTIVO (igual que usuario.estado). */
public record LectorConsultaDto(Long id, String nombre, String numeroLector, String dni, String correo, String telefono,
                                String estado, int vecesBloqueado, int prestamosActivos, BigDecimal deuda,
                                String registroTexto,
                                List<PrestamoConsultaDto> prestamos, List<ReservaConsultaDto> reservas) {

    public static final int MAX_PRESTAMOS = 3;

    public boolean bloqueado() {
        return estado.startsWith("BLOQUEADO");
    }

    public boolean tieneDeuda() {
        return deuda.signum() > 0;
    }

    public String iniciales() {
        String[] p = nombre.trim().split("\\s+");
        String a = p[0].substring(0, 1);
        String b = p.length > 1 ? p[p.length - 1].substring(0, 1) : "";
        return (a + b).toUpperCase();
    }
}