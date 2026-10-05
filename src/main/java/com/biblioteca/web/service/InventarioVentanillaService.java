package com.biblioteca.web.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.CatalogoItemDto;
import com.biblioteca.web.dto.EjemplarRecepcionDto;
import com.biblioteca.web.dto.LibroFormDto;
import com.biblioteca.web.dto.LibroRecepcionDto;
import com.biblioteca.web.dto.ResumenCatalogoDto;
import com.biblioteca.web.dto.ResumenEjemplaresDto;
import com.biblioteca.web.dto.ResumenLibrosDto;

/**
 * Inventario en ventanilla: alta de libros y alta de ejemplares (VERSIÓN CON DATOS DE PRUEBA, sin base de datos).
 * Sigue el modelo: libro (título, ISBN, páginas, portada) 1 → N ejemplar (código de barras, ubicación, estado).
 * Cuando exista la BD solo se reemplaza el cuerpo de los métodos públicos.
 */
@Service
public class InventarioVentanillaService {

    private static final String RECEPCIONISTA = "Recepción";   // luego: la recepcionista autenticada
    private static final Locale ES = new Locale("es", "PE");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", ES);
    private static final Pattern CODIGO = Pattern.compile("^[A-Z0-9-]{3,30}$");
    private static final String ANONIMO = "Autor Anónimo";

    public record Resultado(boolean ok, String mensaje, LibroRecepcionDto libro) {
    }

    /** Estantería + sección (tabla ubicacion). */
    public record Ubicacion(Long id, String estanteria, String seccion) {
        public String texto() {
            return estanteria + " · " + seccion;
        }
    }

    // ----------------------------------------------------------- datos de prueba
    private static class LibroSim {
        final long id; final String isbn, titulo, autores, editorial; final int paginas, tono; final boolean fisico;
        LibroSim(long id, String isbn, String titulo, String autores, String editorial, int paginas, boolean fisico, int tono) {
            this.id = id; this.isbn = isbn; this.titulo = titulo; this.autores = autores; this.editorial = editorial;
            this.paginas = paginas; this.fisico = fisico; this.tono = tono;
        }
    }

    private static class EjemplarSim {
        final long id, libroId, ubicacionId; final String codigo, registradoPor; final LocalDateTime ingreso;
        String estado;
        EjemplarSim(long id, long libroId, String codigo, long ubicacionId, String estado, LocalDateTime ingreso) {
            this.id = id; this.libroId = libroId; this.codigo = codigo; this.ubicacionId = ubicacionId;
            this.estado = estado; this.ingreso = ingreso; this.registradoPor = RECEPCIONISTA;
        }
    }

    private final List<LibroSim> libros = new ArrayList<>();
    private final List<EjemplarSim> ejemplares = new ArrayList<>();
    private final TreeSet<String> editoriales = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private final List<Ubicacion> ubicaciones = List.of(
            new Ubicacion(1L, "A-1", "Literatura"), new Ubicacion(2L, "A-2", "Literatura"),
            new Ubicacion(3L, "B-1", "Ciencias"), new Ubicacion(4L, "C-1", "Historia"));
    private final Map<Long, Integer> colas = new HashMap<>();   // libroId -> lectores en cola de espera (dato de prueba)
    private long sigLibro = 6, sigEjemplar = 10;

    public InventarioVentanillaService() {
        libros.add(new LibroSim(1, "9788466329200", "La ciudad y los perros", "Mario Vargas Llosa", "Alfaguara", 408, true, 1));
        libros.add(new LibroSim(2, "9788420471891", "Rayuela", "Julio Cortázar", "Alfaguara", 600, true, 2));
        libros.add(new LibroSim(3, "9786071612274", "Los ríos profundos", "José María Arguedas", "Fondo de Cultura Económica", 220, true, 3));
        libros.add(new LibroSim(4, "9786071602817", "Pedro Páramo", "Juan Rulfo", "Fondo de Cultura Económica", 160, true, 4));
        libros.add(new LibroSim(5, null, "Tradiciones peruanas", "Ricardo Palma", "Planeta", 350, false, 5));
        libros.forEach(l -> editoriales.add(l.editorial));
        editoriales.add("Penguin Random House");

        LocalDateTime ahora = LocalDateTime.now();
        ejemplares.add(new EjemplarSim(1, 1, "LB-0412", 1, "DISPONIBLE", ahora.minusDays(30)));
        ejemplares.add(new EjemplarSim(2, 1, "LB-0413", 1, "PRESTADO", ahora.minusDays(30)));
        ejemplares.add(new EjemplarSim(3, 2, "LB-0178", 2, "PRESTADO", ahora.minusDays(21)));
        ejemplares.add(new EjemplarSim(4, 3, "LB-0290", 2, "PRESTADO", ahora.minusDays(14)));
        ejemplares.add(new EjemplarSim(5, 3, "LB-0291", 2, "DISPONIBLE", ahora.minusDays(14)));
        ejemplares.add(new EjemplarSim(6, 4, "LB-0096", 1, "DISPONIBLE", ahora.minusDays(9)));
        ejemplares.add(new EjemplarSim(7, 4, "LB-0097", 1, "DANADO", ahora.minusDays(9)));
        colas.put(2L, 2);   // Rayuela está agotado y tiene 2 lectores esperando
    }

    /** Regla del plazo según páginas: hasta 200 → 7 días · 201 a 400 → 14 días · más de 400 → 21 días. */
    public static int plazoDias(int paginas) {
        return paginas <= 200 ? 7 : paginas <= 400 ? 14 : 21;
    }

    // ================================================================== LIBROS
    public synchronized ResumenLibrosDto resumenLibros() {
        int fisicos = (int) libros.stream().filter(l -> l.fisico).count();
        int agotados = (int) libros.stream().filter(l -> l.fisico && total(l) > 0 && disponibles(l) == 0).count();
        return new ResumenLibrosDto(libros.size(), fisicos, libros.size() - fisicos, agotados);
    }

    /** formato: "FISICO", "EN_LINEA" o null (todos). q busca en título, autores, editorial e ISBN. */
    public synchronized List<LibroRecepcionDto> libros(String q, String formato) {
        String t = q == null ? "" : q.trim().toLowerCase(ES);
        return libros.stream()
                .filter(l -> formato == null || formato.isBlank() || (l.fisico ? "FISICO" : "EN_LINEA").equals(formato))
                .filter(l -> t.isEmpty() || l.titulo.toLowerCase(ES).contains(t) || l.autores.toLowerCase(ES).contains(t)
                        || l.editorial.toLowerCase(ES).contains(t) || (l.isbn != null && l.isbn.contains(t)))
                .sorted(Comparator.comparingLong((LibroSim l) -> l.id).reversed())
                .map(this::aDto).toList();
    }

    public synchronized List<String> editoriales() {
        return List.copyOf(editoriales);
    }

    /** Alta de libro. Valida las reglas del documento: ISBN en físicos, archivo en libros en línea, portada, autor anónimo. */
    public synchronized Resultado registrarLibro(LibroFormDto f, String portada, String archivo) {
        String titulo = f.getTitulo() == null ? "" : f.getTitulo().trim();
        String editorial = f.getEditorial() == null ? "" : f.getEditorial().trim();
        boolean fisico = !"EN_LINEA".equals(f.getFormato());

        if (titulo.isEmpty()) return error("Escribe el título del libro.");
        if (titulo.length() > 250) return error("El título es demasiado largo (máximo 250 caracteres).");
        if (editorial.isEmpty()) return error("Indica la editorial.");

        String autores;
        if (f.isAnonimo()) {
            autores = ANONIMO;
        } else {
            List<String> lista = f.getAutores() == null ? List.of()
                    : Arrays.stream(f.getAutores().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
            if (lista.isEmpty()) return error("Indica al menos un autor o marca «Autor anónimo».");
            autores = String.join(", ", lista);
        }

        if (f.getPaginas() == null || f.getPaginas() <= 0) return error("Las páginas deben ser un número mayor que 0.");

        String isbn = f.getIsbn() == null ? "" : f.getIsbn().replaceAll("[\\s-]", "").toUpperCase(ES);
        if (fisico && isbn.isEmpty()) return error("Todo libro físico necesita su ISBN.");
        if (!isbn.isEmpty()) {
            if (!isbn.matches("^\\d{13}$") && !isbn.matches("^\\d{9}[\\dX]$")) return error("El ISBN debe tener 10 o 13 dígitos.");
            if (libros.stream().anyMatch(l -> isbn.equals(l.isbn))) return error("Ya existe un libro con ese ISBN.");
        }

        if (portada == null) return error("La portada es obligatoria: sube la foto (vuelve a elegirla si ya la habías subido).");
        if (!fisico && archivo == null) return error("Un libro en línea necesita su archivo (PDF o EPUB).");

        LibroSim nuevo = new LibroSim(sigLibro++, isbn.isEmpty() ? null : isbn, titulo, autores, editorial,
                f.getPaginas(), fisico, (int) (sigLibro % 6) + 1);
        libros.add(nuevo);
        editoriales.add(editorial);

        String plazo = fisico ? " Plazo de préstamo: " + plazoDias(nuevo.paginas) + " días." : "";
        return new Resultado(true, "«" + titulo + "» quedó registrado en el catálogo." + plazo, aDto(nuevo));
    }

    // ============================================================== EJEMPLARES
    public synchronized ResumenEjemplaresDto resumenEjemplares() {
        return new ResumenEjemplaresDto(ejemplares.size(), contar("DISPONIBLE"), contar("PRESTADO"), contar("DANADO"));
    }

    /** estado: DISPONIBLE | PRESTADO | DANADO | null (todos). q busca en código, título y autores. */
    public synchronized List<EjemplarRecepcionDto> ejemplares(String q, String estado) {
        String t = q == null ? "" : q.trim().toLowerCase(ES);
        return ejemplares.stream()
                .filter(e -> estado == null || estado.isBlank() || e.estado.equals(estado))
                .filter(e -> {
                    LibroSim l = libroPorId(e.libroId);
                    return t.isEmpty() || e.codigo.toLowerCase(ES).contains(t)
                            || l.titulo.toLowerCase(ES).contains(t) || l.autores.toLowerCase(ES).contains(t);
                })
                .sorted(Comparator.comparing((EjemplarSim e) -> e.ingreso).reversed())
                .map(e -> {
                    LibroSim l = libroPorId(e.libroId);
                    return new EjemplarRecepcionDto(e.id, e.codigo, l.titulo, l.autores, ubicacion(e.ubicacionId).texto(),
                            e.estado, e.registradoPor, FECHA_HORA.format(e.ingreso).replace(".", ""));
                }).toList();
    }

    /** Solo los libros FÍSICOS tienen ejemplares (para el selector del formulario). */
    public synchronized List<LibroRecepcionDto> librosFisicos() {
        return libros.stream().filter(l -> l.fisico).sorted(Comparator.comparing((LibroSim l) -> l.titulo)).map(this::aDto).toList();
    }

    public List<Ubicacion> ubicaciones() {
        return ubicaciones;
    }

    /** Alta de ejemplar: queda como DISPONIBLE y registrado a nombre de la recepcionista, con fecha y hora. */
    public synchronized Resultado registrarEjemplar(Long libroId, String codigo, Long ubicacionId) {
        if (libroId == null) return error("Elige el libro al que pertenece la copia.");
        LibroSim libro = libros.stream().filter(l -> l.id == libroId).findFirst().orElse(null);
        if (libro == null) return error("No se encontró el libro elegido.");
        if (!libro.fisico) return error("Solo los libros físicos tienen ejemplares; los libros en línea no llevan copias.");

        String cod = codigo == null ? "" : codigo.trim().toUpperCase(ES);
        if (cod.isEmpty()) return error("Escanea o escribe el código de barras de la copia.");
        if (!CODIGO.matcher(cod).matches()) return error("El código solo puede tener letras, números y guiones (de 3 a 30 caracteres).");
        if (ejemplares.stream().anyMatch(e -> e.codigo.equals(cod))) return error("El código " + cod + " ya está registrado en otro ejemplar.");

        Ubicacion ub = ubicaciones.stream().filter(u -> u.id().equals(ubicacionId)).findFirst().orElse(null);
        if (ub == null) return error("Elige la estantería donde se guardará.");

        ejemplares.add(new EjemplarSim(sigEjemplar++, libro.id, cod, ub.id(), "DISPONIBLE", LocalDateTime.now()));
        return new Resultado(true, "Ejemplar " + cod + " registrado: «" + libro.titulo + "» en " + ub.texto()
                + ". Disponibles ahora: " + disponibles(libro) + " de " + total(libro) + ".", aDto(libro));
    }

    // ======================================================== CATÁLOGO (consulta)
    public synchronized ResumenCatalogoDto resumenCatalogo() {
        int conStock = (int) libros.stream().filter(l -> !l.fisico || disponibles(l) > 0).count();
        int enCola = (int) libros.stream().filter(l -> colas.getOrDefault(l.id, 0) > 0).count();
        return new ResumenCatalogoDto(libros.size(), conStock, enCola);
    }

    /** filtro: DISPONIBLES | AGOTADOS | COLA | EN_LINEA | null (todos). q busca en título, autor, editorial e ISBN. */
    public synchronized List<CatalogoItemDto> catalogo(String q, String filtro) {
        String t = q == null ? "" : q.trim().toLowerCase(ES);
        return libros.stream()
                .filter(l -> t.isEmpty() || l.titulo.toLowerCase(ES).contains(t) || l.autores.toLowerCase(ES).contains(t)
                        || l.editorial.toLowerCase(ES).contains(t) || (l.isbn != null && l.isbn.contains(t)))
                .filter(l -> {
                    if (filtro == null || filtro.isBlank()) return true;
                    return switch (filtro) {
                        case "DISPONIBLES" -> l.fisico && disponibles(l) > 0;
                        case "AGOTADOS" -> l.fisico && total(l) > 0 && disponibles(l) == 0;
                        case "COLA" -> colas.getOrDefault(l.id, 0) > 0;
                        case "EN_LINEA" -> !l.fisico;
                        default -> true;
                    };
                })
                .sorted(Comparator.comparing((LibroSim l) -> l.titulo))
                .map(l -> {
                    List<EjemplarSim> copias = ejemplares.stream().filter(e -> e.libroId == l.id).toList();
                    String ub = copias.stream().filter(e -> "DISPONIBLE".equals(e.estado))
                            .map(e -> ubicacion(e.ubicacionId).texto()).distinct().collect(Collectors.joining(", "));
                    return new CatalogoItemDto(l.id, l.titulo, l.autores, l.editorial, l.isbn, l.paginas, l.fisico,
                            plazoDias(l.paginas), disponibles(l), copias.size(),
                            (int) copias.stream().filter(e -> "PRESTADO".equals(e.estado)).count(),
                            (int) copias.stream().filter(e -> "DANADO".equals(e.estado)).count(),
                            colas.getOrDefault(l.id, 0), ub);
                }).toList();
    }

    /** Copias de un título (para la consulta de catálogo). */
    public synchronized List<EjemplarRecepcionDto> ejemplaresDeLibro(long libroId) {
        return ejemplares.stream().filter(e -> e.libroId == libroId)
                .sorted(Comparator.comparing((EjemplarSim e) -> e.codigo))
                .map(e -> {
                    LibroSim l = libroPorId(e.libroId);
                    return new EjemplarRecepcionDto(e.id, e.codigo, l.titulo, l.autores, ubicacion(e.ubicacionId).texto(),
                            e.estado, e.registradoPor, FECHA_HORA.format(e.ingreso).replace(".", ""));
                }).toList();
    }

    // ------------------------------------------------------------------ helpers
    private LibroRecepcionDto aDto(LibroSim l) {
        return new LibroRecepcionDto(l.id, l.titulo, l.autores, l.editorial, l.isbn, l.paginas, l.fisico,
                plazoDias(l.paginas), disponibles(l), total(l), l.tono);
    }

    private int total(LibroSim l) {
        return (int) ejemplares.stream().filter(e -> e.libroId == l.id).count();
    }

    /** Stock calculado: cuenta los ejemplares en estado DISPONIBLE. */
    private int disponibles(LibroSim l) {
        return (int) ejemplares.stream().filter(e -> e.libroId == l.id && "DISPONIBLE".equals(e.estado)).count();
    }

    private int contar(String estado) {
        return (int) ejemplares.stream().filter(e -> e.estado.equals(estado)).count();
    }

    private LibroSim libroPorId(long id) {
        return libros.stream().filter(l -> l.id == id).findFirst().orElseThrow();
    }

    private Ubicacion ubicacion(long id) {
        return ubicaciones.stream().filter(u -> u.id() == id).findFirst().orElseThrow();
    }

    private Resultado error(String msg) {
        return new Resultado(false, msg, null);
    }
}