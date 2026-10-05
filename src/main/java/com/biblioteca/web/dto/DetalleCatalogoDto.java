package com.biblioteca.web.dto;

import java.util.List;

public record DetalleCatalogoDto(CatalogoLibroDto libro, List<EjemplarRecepcionDto> ejemplares) {
}