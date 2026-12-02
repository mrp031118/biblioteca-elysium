package com.biblioteca.web.dto;

/**
 * Una reserva vista desde la ventanilla (tabla reserva + usuario + libro).
 * estado: EN_COLA o DISPONIBLE.
 * venceIso / venceTexto: reserva.fecha_vence (solo cuando está DISPONIBLE: +24 h).
 * vencida: pasó la hora límite y el lector no la recogió.
 * venceHoy: vence hoy (y todavía está a tiempo).
 */
public record ReservaVentanillaDto(
        Long id,
        String titulo,
        String autor,
        String portada,
        String lector,
        String numeroLector,
        String dni,
        String estado,
        int posicion,
        String fechaReservaTexto,
        String venceIso,
        String venceTexto,
        boolean vencida,
        boolean venceHoy,
        String imagen) {     // foto real de la portada (libro.portada_url)
}