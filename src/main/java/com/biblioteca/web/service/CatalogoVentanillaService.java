package com.biblioteca.web.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.CatalogoLibroDto;
import com.biblioteca.web.dto.DetalleCatalogoDto;
import com.biblioteca.web.dto.EjemplarRecepcionDto;
import com.biblioteca.web.dto.LibroRecepcionDto;
import com.biblioteca.web.dto.ResumenCatalogoDto;

/**
 * Consulta del catálogo en ventanilla (solo lectura). Usa los libros y ejemplares del servicio de Inventario.
 * La cola de espera es de prueba; con la BD sale de reserva (estado EN_COLA) agrupada por libro.
 */
@Service
public class CatalogoVentanillaService {

    /** libroId → lectores en cola (datos de prueba). */
    private static final Map<Long, Integer> COLA = Map.of(2L, 2, 3L, 1);

    private final InventarioVentanillaService inventario;

    public CatalogoVentanillaService(InventarioVentanillaService inventario) {
        this.inventario = inventario;
    }

    public ResumenCatalogoDto resumen() {
        List<CatalogoLibroDto> todos = libros(null, null);
        int disponibles = (int) todos.stream().filter(l -> !l.fisico() || l.disponibles() > 0).count();
        return new ResumenCatalogoDto(todos.size(), disponibles, todos.stream().mapToInt(CatalogoLibroDto::enCola).sum());
    }

    /** q busca en título, autor, editorial e ISBN. filtro: FISICO | EN_LINEA | DISPONIBLES | COLA | null (todos). */
    public List<CatalogoLibroDto> libros(String q, String filtro) {
        String formato = "FISICO".equals(filtro) || "EN_LINEA".equals(filtro) ? filtro : null;
        return inventario.libros(q, formato).stream().map(this::aDto)
                .filter(l -> filtro == null || switch (filtro) {
                    case "DISPONIBLES" -> !l.fisico() || l.disponibles() > 0;
                    case "COLA" -> l.enCola() > 0;
                    default -> true;
                })
                .sorted(Comparator.comparing(CatalogoLibroDto::titulo, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    public Optional<DetalleCatalogoDto> detalle(Long id) {
        return libros(null, null).stream().filter(l -> l.id().equals(id)).findFirst()
                .map(l -> new DetalleCatalogoDto(l, inventario.ejemplaresDeLibro(l.id())));
    }

    private CatalogoLibroDto aDto(LibroRecepcionDto l) {
        String ubicaciones = !l.fisico() ? "" : inventario.ejemplaresDeLibro(l.id()).stream()
                .filter(e -> "DISPONIBLE".equals(e.estado())).map(EjemplarRecepcionDto::ubicacion)
                .distinct().collect(Collectors.joining(", "));
        return new CatalogoLibroDto(l.id(), l.titulo(), l.autores(), l.editorial(), l.isbn(), l.paginas(), l.fisico(),
                l.plazoDias(), l.disponibles(), l.total(), COLA.getOrDefault(l.id(), 0), ubicaciones, l.tono());
    }
}