package com.biblioteca.web.dto;

public record LibroDto(
        Long id,
        String titulo,
        String autor,
        String categoria,
        int anio,
        int disponibles,
        String portada,      // color de la tapa dibujada (teal, ocre...)
        String imagen) {     // foto real de la portada (libro.portada_url); se muestra en la ventana de detalle

}
