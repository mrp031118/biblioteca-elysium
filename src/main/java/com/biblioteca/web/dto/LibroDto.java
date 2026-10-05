package com.biblioteca.web.dto;

public record LibroDto(
        Long id,
        String titulo,
        String autor,
        String categoria,
        int anio,
        int disponibles,
        String portada) {

}
