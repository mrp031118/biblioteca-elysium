package com.biblioteca.web.dto;

/** Título del catálogo con su disponibilidad. ubicaciones = estanterías donde hay copias disponibles. */
public record CatalogoLibroDto(Long id, String titulo, String autores, String editorial, String isbn, int paginas,
                               boolean fisico, int plazoDias, int disponibles, int total, int enCola,
                               String ubicaciones, int tono, String imagen) {

    public boolean agotado() {
        return fisico && total > 0 && disponibles == 0;
    }
}