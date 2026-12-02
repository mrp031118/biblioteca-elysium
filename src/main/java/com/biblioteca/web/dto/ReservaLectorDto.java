package com.biblioteca.web.dto;


/**
 * Una reserva en curso del lector (reserva.estado EN_COLA o DISPONIBLE).
 * fechaReservaTexto: reserva.fecha_reserva (NUEVO).
 * venceIso: fecha y hora límite para recogerlo (solo cuando está DISPONIBLE: +24 h).
 */
public record ReservaLectorDto(
        Long id,
        String titulo,
        String autor,
        String portada,
        String fechaReservaTexto,
        String estado,
        int posicion,
        String venceIso,
        String imagen) {     // foto real de la portada (libro.portada_url)
}