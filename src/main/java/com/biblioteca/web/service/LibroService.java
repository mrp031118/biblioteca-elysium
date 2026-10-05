package com.biblioteca.web.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.LibroDto;

/** Catálogo público (visitantes): los libros físicos reales, con su disponibilidad calculada. */
@Service
public class LibroService {

    private final CatalogoService catalogo;

    public LibroService(CatalogoService catalogo) {
        this.catalogo = catalogo;
    }

    public List<String> categorias() {
        return catalogo.categoriasFisicos();
    }

    /** Hasta 4 libros para la página de inicio: primero los que se pueden llevar hoy. */
    public List<LibroDto> destacados() {
        return catalogo.buscarFisicos(null, null).stream()
                .sorted((a, b) -> Boolean.compare(b.disponibles() > 0, a.disponibles() > 0))
                .limit(4)
                .toList();
    }

    /** Filtra por categoría y por texto (título, autor, categoría o editorial), sin importar tildes ni mayúsculas. */
    public List<LibroDto> buscar(String texto, String categoria) {
        return catalogo.buscarFisicos(texto, categoria);
    }
}
