package com.biblioteca.web.dto;

/**
 * Una copia física del libro.
 * estado: DISPONIBLE, PRESTADO o DANADO (igual que ejemplar.estado).
 */
public record EjemplarVentanillaDto(
        Long id,
        String codigoBarras,
        String isbn,
        String titulo,
        String autor,
        String portada,
        int paginas,
        String ubicacion,
        String estado,
        String imagen) {     // foto real de la portada (libro.portada_url)
}