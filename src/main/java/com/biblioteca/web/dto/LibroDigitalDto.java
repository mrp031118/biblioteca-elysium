package com.biblioteca.web.dto;

/**
 * Un libro en línea (libro.formato = 'EN_LINEA').
 * archivoUrl: libro.archivo_url (obligatorio para libros en línea según la base).
 * Los libros en línea no tienen ejemplares: no cuentan para el máximo de 3 préstamos ni generan multas.
 */
public record LibroDigitalDto(
        Long id,
        String titulo,
        String autor,
        String categoria,
        int anio,
        int paginas,
        String portada,
        String archivoUrl,
        String imagen) {     // foto real de la portada (libro.portada_url)
}
