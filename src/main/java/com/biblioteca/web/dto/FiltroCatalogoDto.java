package com.biblioteca.web.dto;

public record FiltroCatalogoDto(String q, String categoria) {
 
    public FiltroCatalogoDto {
        q = (q == null) ? "" : q;
        categoria = (categoria == null || categoria.isBlank()) ? "Todos" : categoria;
    }
}
