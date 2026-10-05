package com.biblioteca.web.dto;

/** Fila de la consulta de catálogo en ventanilla. ubicaciones = estanterías donde hay copias DISPONIBLES. */
public record CatalogoItemDto(Long id, String titulo, String autores, String editorial, String isbn, int paginas,
                              boolean fisico, int plazoDias, int disponibles, int total, int prestados, int danados,
                              int enCola, String ubicaciones) {
}