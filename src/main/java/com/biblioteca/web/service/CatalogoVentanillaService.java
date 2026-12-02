package com.biblioteca.web.service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.CatalogoLibroDto;
import com.biblioteca.web.dto.DetalleCatalogoDto;
import com.biblioteca.web.dto.LibroRecepcionDto;
import com.biblioteca.web.dto.ResumenCatalogoDto;
import com.biblioteca.web.entity.Ejemplar;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.repository.EjemplarRepository;
import com.biblioteca.web.repository.ReservaRepository;

/**
 * Consulta del catálogo en ventanilla (solo lectura), con datos reales:
 * disponibilidad, estanterías donde hay copias y cuántos lectores esperan cada título.
 */
@Service
@Transactional(readOnly = true)
public class CatalogoVentanillaService {

    private final InventarioVentanillaService inventario;
    private final ReservaRepository reservas;
    private final EjemplarRepository ejemplares;

    public CatalogoVentanillaService(InventarioVentanillaService inventario, ReservaRepository reservas,
                                     EjemplarRepository ejemplares) {
        this.inventario = inventario;
        this.reservas = reservas;
        this.ejemplares = ejemplares;
    }

    public ResumenCatalogoDto resumen() {
        List<CatalogoLibroDto> todos = libros(null, null);
        int disponibles = (int) todos.stream().filter(l -> !l.fisico() || l.disponibles() > 0).count();
        return new ResumenCatalogoDto(todos.size(), disponibles, todos.stream().mapToInt(CatalogoLibroDto::enCola).sum());
    }

    /** q busca en título, autor, editorial, categoría e ISBN. filtro: FISICO | EN_LINEA | DISPONIBLES | COLA | null (todos). */
    public List<CatalogoLibroDto> libros(String q, String filtro) {
        String formato = "FISICO".equals(filtro) || "EN_LINEA".equals(filtro) ? filtro : null;

        // Lectores esperando cada libro: reservas EN_COLA agrupadas por libro
        Map<Long, Integer> enCola = new HashMap<>();
        for (Object[] fila : reservas.contarPorLibro(Reserva.Estado.EN_COLA)) {
            enCola.put(((Number) fila[0]).longValue(), ((Number) fila[1]).intValue());
        }
        // Estanterías donde hay copias DISPONIBLE de cada libro
        Map<Long, List<String>> estantes = new HashMap<>();
        for (Ejemplar e : ejemplares.findConTodoByOrderByFechaIngresoDesc()) {
            if (e.getEstado() == Ejemplar.Estado.DISPONIBLE) {
                estantes.computeIfAbsent(e.getLibro().getId(), k -> new java.util.ArrayList<>())
                        .add(e.getUbicacion().getEstanteria() + " · " + e.getUbicacion().getSeccion());
            }
        }

        return inventario.libros(q, formato).stream()
                .map(l -> aDto(l, enCola.getOrDefault(l.id(), 0), estantes.getOrDefault(l.id(), List.of())))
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

    private CatalogoLibroDto aDto(LibroRecepcionDto l, int enCola, List<String> estantes) {
        String ubicaciones = estantes.stream().distinct().sorted().collect(Collectors.joining(", "));
        return new CatalogoLibroDto(l.id(), l.titulo(), l.autores(), l.editorial(), l.isbn(), l.paginas(), l.fisico(),
                l.plazoDias(), l.disponibles(), l.total(), enCola, ubicaciones, l.tono(), l.imagen());
    }
}