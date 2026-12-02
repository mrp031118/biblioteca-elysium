package com.biblioteca.web.dto;

import java.util.List;

/** La cola de espera (reservas EN_COLA, ordenadas por posicion) de un libro. */
public record ColaLibroDto(
        Long libroId,
        String titulo,
        String autor,
        String portada,
        List<ReservaVentanillaDto> reservas,
        String imagen) {     // foto real de la portada (libro.portada_url)
}