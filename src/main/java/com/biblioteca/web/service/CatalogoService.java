package com.biblioteca.web.service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.LibroDigitalDto;
import com.biblioteca.web.dto.LibroDto;
import com.biblioteca.web.entity.Autor;
import com.biblioteca.web.entity.Ejemplar;
import com.biblioteca.web.entity.Libro;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.repository.EjemplarRepository;
import com.biblioteca.web.repository.LibroRepository;
import com.biblioteca.web.repository.ReservaRepository;

/**
 * Lectura del catálogo desde la base de datos. Lo usan el catálogo público y el espacio del Lector,
 * para que los dos muestren exactamente lo mismo.
 *
 * De dónde sale cada dato de la tarjeta:
 *  - categoria:   libro.categoria.
 *  - anio:        libro.anio_publicacion (si está vacío va 0 y la tarjeta no muestra el año).
 *  - portada:     color de la tapa dibujada, elegido según el id (siempre el mismo para cada libro).
 *  - disponibles: se CALCULA (ejemplares DISPONIBLE menos los apartados por reservas); nunca se escribe a mano.
 */
@Service
@Transactional(readOnly = true)
public class CatalogoService {

    public static final String TODOS = "Todos";
    private static final String[] TONOS = { "teal", "ocre", "mostaza", "azul", "arena", "rojo", "verde", "pizarra" };
    private static final Locale ES = Locale.forLanguageTag("es-PE");

    private final LibroRepository libros;
    private final EjemplarRepository ejemplares;
    private final ReservaRepository reservas;

    public CatalogoService(LibroRepository libros, EjemplarRepository ejemplares, ReservaRepository reservas) {
        this.libros = libros;
        this.ejemplares = ejemplares;
        this.reservas = reservas;
    }

    // ------------------------------------------------------------ libros físicos
    /** Búsqueda por título, autor, categoría o editorial, sin distinguir mayúsculas ni tildes. */
    public List<LibroDto> buscarFisicos(String q, String categoria) {
        Map<Long, int[]> stock = stockPorLibro();
        return libros.findConAutoresByFormato(Libro.Formato.FISICO).stream()
                .filter(l -> coincide(l, q, categoria))
                .map(l -> aDto(l, stock))
                .sorted(Comparator.comparing(d -> normalizar(d.titulo())))
                .toList();
    }

    /** Los libros indicados, en el mismo orden de la lista de ids (para "Mis favoritos"). */
    public List<LibroDto> porIds(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, int[]> stock = stockPorLibro();
        Map<Long, LibroDto> porId = new HashMap<>();
        for (Libro l : libros.findConAutoresByIdIn(ids)) {
            porId.put(l.getId(), aDto(l, stock));
        }
        return ids.stream().map(porId::get).filter(d -> d != null).toList();
    }

    /** "Todos" + las categorías de los libros físicos (ordenadas). */
    public List<String> categoriasFisicos() {
        return categorias(Libro.Formato.FISICO);
    }

    /** Ejemplares totales por libro (sin contar los dañados), para "3 de 8 ejemplares". */
    public Map<Long, Integer> totalesEjemplares() {
        Map<Long, Integer> totales = new HashMap<>();
        for (Libro l : libros.findConAutoresByFormato(Libro.Formato.FISICO)) {
            totales.put(l.getId(), 0);                   // los libros sin copias también deben aparecer (0)
        }
        stockPorLibro().forEach((id, s) -> totales.put(id, s[1]));
        return totales;
    }

    // ----------------------------------------------------------- libros en línea
    public List<LibroDigitalDto> buscarDigitales(String q, String categoria) {
        return libros.findConAutoresByFormato(Libro.Formato.EN_LINEA).stream()
                .filter(l -> coincide(l, q, categoria))
                .map(this::aDigital)
                .sorted(Comparator.comparing(d -> normalizar(d.titulo())))
                .toList();
    }

    /** "Todos" + las categorías de los libros en línea (ordenadas). */
    public List<String> categoriasDigitales() {
        return categorias(Libro.Formato.EN_LINEA);
    }

    /** Un libro en línea, o null si no existe o es físico. */
    public LibroDigitalDto digital(Long id) {
        return libros.findConAutoresById(id)
                .filter(l -> l.getFormato() == Libro.Formato.EN_LINEA)
                .map(this::aDigital)
                .orElse(null);
    }

    // ------------------------------------------------------------------ ayudas
    /** ¿El libro es de esa categoría y contiene el texto buscado (en título, autor, categoría o editorial)? */
    private static boolean coincide(Libro l, String q, String categoria) {
        boolean todas = categoria == null || categoria.isBlank() || TODOS.equalsIgnoreCase(categoria);
        if (!todas && !l.getCategoria().equalsIgnoreCase(categoria)) {
            return false;
        }
        String texto = normalizar(q);
        String editorial = l.getEditorial() == null ? "" : l.getEditorial().getNombre();
        return texto.isEmpty()
                || normalizar(l.getTitulo() + " " + autores(l.getAutores()) + " " + l.getCategoria() + " " + editorial)
                        .contains(texto);
    }

    private List<String> categorias(Libro.Formato formato) {
        List<String> lista = new ArrayList<>();
        lista.add(TODOS);
        lista.addAll(libros.findConAutoresByFormato(formato).stream()
                .map(Libro::getCategoria)
                .collect(Collectors.toCollection(TreeSet::new)));
        return lista;
    }

    private LibroDto aDto(Libro l, Map<Long, int[]> stock) {
        int[] s = stock.getOrDefault(l.getId(), new int[] { 0, 0 });
        return new LibroDto(l.getId(), l.getTitulo(), autores(l.getAutores()), l.getCategoria(), anio(l), s[0],
                tono(l.getId()), l.getPortadaUrl());
    }

    private LibroDigitalDto aDigital(Libro l) {
        return new LibroDigitalDto(l.getId(), l.getTitulo(), autores(l.getAutores()), l.getCategoria(), anio(l),
                l.getPaginas(), tono(l.getId()), l.getArchivoUrl(), l.getPortadaUrl());
    }

    /** 0 = sin año registrado (las tarjetas no lo muestran). */
    private static int anio(Libro l) {
        return l.getAnioPublicacion() == null ? 0 : l.getAnioPublicacion();
    }

    /** Por libro: [0] = copias que se pueden ofrecer ahora, [1] = copias totales sin las dañadas. */
    public Map<Long, int[]> stockPorLibro() {
        Map<Long, int[]> stock = new HashMap<>();
        for (Object[] fila : ejemplares.contarPorLibroYEstado()) {
            Long libroId = ((Number) fila[0]).longValue();
            Ejemplar.Estado estado = (Ejemplar.Estado) fila[1];
            int cantidad = ((Number) fila[2]).intValue();
            int[] s = stock.computeIfAbsent(libroId, k -> new int[2]);
            if (estado == Ejemplar.Estado.DISPONIBLE) {
                s[0] += cantidad;
            }
            if (estado != Ejemplar.Estado.DANADO) {
                s[1] += cantidad;
            }
        }
        // Una copia apartada para una reserva DISPONIBLE ya no se le ofrece a otra persona
        for (Object[] fila : reservas.contarPorLibro(Reserva.Estado.DISPONIBLE)) {
            int[] s = stock.get(((Number) fila[0]).longValue());
            if (s != null) {
                s[0] = Math.max(0, s[0] - ((Number) fila[1]).intValue());
            }
        }
        return stock;
    }

    /** "Autor 1, Autor 2" en orden alfabético. */
    public static String autores(Collection<Autor> autores) {
        if (autores == null || autores.isEmpty()) {
            return "Autor Anónimo";
        }
        return autores.stream().map(Autor::getNombre).sorted().collect(Collectors.joining(", "));
    }

    /** Color de la tapa dibujada (clases .portada--teal, .portada--ocre... de estilos.css). */
    public static String tono(Long libroId) {
        return TONOS[(int) (libroId % TONOS.length)];
    }

    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(ES);
    }
}
