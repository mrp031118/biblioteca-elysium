package com.biblioteca.web.dto;

/** Fila del catálogo en la pantalla Libros. disponibles se CALCULA contando ejemplares DISPONIBLE (nunca se escribe a mano). */
public record LibroRecepcionDto(Long id, String titulo, String autores, String editorial, String isbn,
                                int paginas, boolean fisico, int plazoDias,
                                int disponibles, int total, int tono,
                                String imagen) {           // foto real de la portada (libro.portada_url)
}