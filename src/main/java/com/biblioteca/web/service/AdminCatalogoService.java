package com.biblioteca.web.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.AdminCatalogoDto.Autor;
import com.biblioteca.web.dto.AdminCatalogoDto.Editorial;
import com.biblioteca.web.dto.AdminCatalogoDto.Libro;
import com.biblioteca.web.dto.AdminCatalogoDto.LibroForm;
import com.biblioteca.web.dto.AdminCatalogoDto.Resultado;
import com.biblioteca.web.dto.AdminCatalogoDto.ResumenCatalogo;
import com.biblioteca.web.dto.AdminCatalogoDto.Stock;
import com.biblioteca.web.dto.AdminCatalogoDto.Ubicacion;

/**
 * Gestión de catálogo del Administrador (VERSIÓN CON DATOS DE PRUEBA, sin base de datos): libros, editoriales,
 * autores y ubicaciones. Reglas del modelo: ISBN obligatorio en físicos, archivo obligatorio en libros en línea,
 * portada obligatoria, «Autor Anónimo» solo cuando la obra no tiene autor, y stock = ejemplares DISPONIBLE.
 * Con la BD: tablas libro, libro_autor, autor, editorial, ubicacion y ejemplar; solo se reemplazan los métodos públicos.
 */
@Service
public class AdminCatalogoService {

    private static final Locale ES = new Locale("es", "PE");
    private static final String ANONIMO = "Autor Anónimo";

    // ----------------------------------------------------------- datos de prueba
    private static class EditorialSim { final long id; String nombre;
        EditorialSim(long id, String nombre) { this.id = id; this.nombre = nombre; } }

    private static class AutorSim { final long id; String nombre; final boolean anonimo;
        AutorSim(long id, String nombre, boolean anonimo) { this.id = id; this.nombre = nombre; this.anonimo = anonimo; } }

    private static class UbicSim { final long id; String estanteria, seccion;
        UbicSim(long id, String estanteria, String seccion) { this.id = id; this.estanteria = estanteria; this.seccion = seccion; } }

    private static class LibroSim {
        final long id; final int tono; String isbn, titulo, formato, portada, archivo; long editorialId; int paginas; List<Long> autores;
        LibroSim(long id, String isbn, String titulo, String formato, String portada, String archivo,
                 long editorialId, int paginas, int tono, List<Long> autores) {
            this.id = id; this.isbn = isbn; this.titulo = titulo; this.formato = formato; this.portada = portada;
            this.archivo = archivo; this.editorialId = editorialId; this.paginas = paginas; this.tono = tono; this.autores = autores;
        }
    }

    private record EjemplarSim(long libroId, long ubicacionId, String estado) {
    }

    private final List<EditorialSim> editoriales = new ArrayList<>();
    private final List<AutorSim> autores = new ArrayList<>();
    private final List<UbicSim> ubicaciones = new ArrayList<>();
    private final List<LibroSim> libros = new ArrayList<>();
    private final List<EjemplarSim> ejemplares = new ArrayList<>();
    private long sigLibro = 10, sigEditorial = 6, sigAutor = 11, sigUbicacion = 7;

    public AdminCatalogoService() {
        editoriales.addAll(List.of(new EditorialSim(1, "Alfaguara"), new EditorialSim(2, "Penguin Random House"),
                new EditorialSim(3, "Planeta"), new EditorialSim(4, "Fondo de Cultura Económica"), new EditorialSim(5, "Siglo XXI")));
        autores.addAll(List.of(new AutorSim(1, ANONIMO, true), new AutorSim(2, "Gabriel García Márquez", false),
                new AutorSim(3, "Mario Vargas Llosa", false), new AutorSim(4, "Tulio Halperín Donghi", false),
                new AutorSim(5, "Octavio Paz", false), new AutorSim(6, "Julio Cortázar", false),
                new AutorSim(7, "Eduardo Galeano", false), new AutorSim(8, "Isabel Allende", false),
                new AutorSim(9, "Paulo Freire", false), new AutorSim(10, "Ricardo Palma", false)));
        ubicaciones.addAll(List.of(new UbicSim(1, "A-1", "Literatura"), new UbicSim(2, "A-2", "Literatura"),
                new UbicSim(3, "B-1", "Ciencias"), new UbicSim(4, "C-1", "Historia"),
                new UbicSim(5, "D-1", "Ensayo"), new UbicSim(6, "D-2", "Educación")));

        //     id  isbn             título                              edit pág tono ubic total disp dañ  autores
        sembrar(1, "9788497592208", "Cien años de soledad",              2, 471, 1, 1, 8, 3, 0, 2);
        sembrar(2, "9788466329200", "La ciudad y los perros",            1, 408, 3, 1, 5, 0, 0, 3);
        sembrar(3, "9789879192412", "Historia de América Latina",        5, 640, 4, 4, 10, 6, 1, 4);
        sembrar(4, "9786071612274", "El laberinto de la soledad",        4, 191, 2, 5, 4, 2, 0, 5);
        sembrar(5, "9788420471891", "Rayuela",                           1, 600, 4, 2, 7, 4, 0, 6);
        sembrar(6, "9789682320133", "Las venas abiertas de América Latina", 5, 480, 5, 4, 6, 1, 0, 7);
        sembrar(7, "9788401242083", "La casa de los espíritus",          3, 433, 6, 1, 9, 5, 0, 8);
        sembrar(8, "9786070304774", "Pedagogía del oprimido",            5, 250, 1, 6, 3, 0, 1, 9);
        libros.add(new LibroSim(9, null, "Tradiciones peruanas", "EN_LINEA", "/img/portadas/9.jpg",
                "/archivos/tradiciones-peruanas.pdf", 3, 350, 5, List.of(10L)));
    }

    private void sembrar(long id, String isbn, String titulo, long editorial, int paginas, int tono,
                         long ubicacion, int total, int disponibles, int danados, long autor) {
        libros.add(new LibroSim(id, isbn, titulo, "FISICO", "/img/portadas/" + id + ".jpg", null,
                editorial, paginas, tono, List.of(autor)));
        for (int i = 0; i < total; i++) {
            ejemplares.add(new EjemplarSim(id, ubicacion,
                    i < disponibles ? "DISPONIBLE" : i < disponibles + danados ? "DANADO" : "PRESTADO"));
        }
    }

    // ================================================================== LIBROS
    public synchronized ResumenCatalogo resumen() {
        List<Libro> todos = libros(null, null);
        return new ResumenCatalogo(todos.size(), (int) ejemplares.stream().filter(e -> "DISPONIBLE".equals(e.estado())).count(),
                (int) todos.stream().filter(Libro::agotado).count());
    }

    /** Conteo global de ejemplares por estado (para la dona del dashboard). */
    public synchronized Stock stock() {
        return new Stock(ejemplares.size(), contar("DISPONIBLE"), contar("PRESTADO"), contar("DANADO"));
    }

    /** formato: FISICO | EN_LINEA | null. q busca en título, autores, editorial e ISBN. */
    public synchronized List<Libro> libros(String q, String formato) {
        String t = q == null ? "" : q.trim().toLowerCase(ES);
        return libros.stream().map(this::aDto)
                .filter(l -> formato == null || formato.isBlank() || l.formato().equals(formato))
                .filter(l -> t.isEmpty() || l.titulo().toLowerCase(ES).contains(t) || l.autores().toLowerCase(ES).contains(t)
                        || l.editorial().toLowerCase(ES).contains(t) || (l.isbn() != null && l.isbn().contains(t)))
                .sorted(Comparator.comparing(Libro::id)).toList();
    }

    public synchronized Resultado guardarLibro(LibroForm f) {
        String titulo = limpio(f.getTitulo());
        boolean fisico = !"EN_LINEA".equals(f.getFormato());
        if (titulo.isEmpty()) return err("Escribe el título del libro.");
        if (titulo.length() > 250) return err("El título es demasiado largo (máximo 250 caracteres).");
        if (f.getEditorialId() == null || editorial(f.getEditorialId()) == null) return err("Elige la editorial.");

        List<Long> ids = f.getAutores() == null ? List.of() : f.getAutores().stream().distinct().toList();
        if (ids.isEmpty() || ids.stream().anyMatch(a -> autor(a) == null)) {
            return err("Elige al menos un autor (o «Autor Anónimo» si la obra no tiene).");
        }
        if (ids.size() > 1 && ids.stream().anyMatch(a -> autor(a).anonimo)) {
            return err("«Autor Anónimo» no se combina con otros autores.");
        }
        if (f.getPaginas() == null || f.getPaginas() <= 0) return err("Las páginas deben ser un número mayor que 0.");

        String isbn = f.getIsbn() == null ? "" : f.getIsbn().replaceAll("[\\s-]", "").toUpperCase(ES);
        if (fisico && isbn.isEmpty()) return err("Todo libro físico necesita su ISBN.");
        if (!isbn.isEmpty()) {
            if (!isbn.matches("^\\d{13}$") && !isbn.matches("^\\d{9}[\\dX]$")) return err("El ISBN debe tener 10 o 13 dígitos.");
            final String isbnFinal = isbn;
            if (libros.stream().anyMatch(l -> isbnFinal.equals(l.isbn) && (f.getId() == null || l.id != f.getId()))) {
                return err("Ya existe otro libro con ese ISBN.");
            }
        }

        String portada = limpio(f.getPortadaUrl());
        if (portada.isEmpty()) return err("La portada es obligatoria: indica su URL o ruta.");
        if (portada.length() > 300) return err("La URL de la portada es demasiado larga (máximo 300 caracteres).");
        String archivo = limpio(f.getArchivoUrl());
        if (!fisico && archivo.isEmpty()) return err("Un libro en línea necesita la URL de su archivo.");
        if (archivo.length() > 300) return err("La URL del archivo es demasiado larga (máximo 300 caracteres).");

        LibroSim existente = null;
        if (f.getId() != null) {
            existente = libro(f.getId());
            if (existente == null) return err("No se encontró el libro que intentas editar.");
            if (!fisico && "FISICO".equals(existente.formato) && ejemplaresDe(existente.id) > 0) {
                return err("No puedes pasar a «En línea» un libro que ya tiene ejemplares registrados.");
            }
        }

        if (existente == null) {
            libros.add(new LibroSim(sigLibro, isbn.isEmpty() ? null : isbn, titulo, fisico ? "FISICO" : "EN_LINEA", portada,
                    fisico ? null : archivo, f.getEditorialId(), f.getPaginas(), (int) (sigLibro % 6) + 1, new ArrayList<>(ids)));
            sigLibro++;
            return ok("«" + titulo + "» quedó registrado en el catálogo.");
        }
        existente.titulo = titulo;
        existente.isbn = isbn.isEmpty() ? null : isbn;
        existente.formato = fisico ? "FISICO" : "EN_LINEA";
        existente.portada = portada;
        existente.archivo = fisico ? null : archivo;
        existente.editorialId = f.getEditorialId();
        existente.paginas = f.getPaginas();
        existente.autores = new ArrayList<>(ids);
        return ok("«" + titulo + "» se actualizó correctamente.");
    }

    public synchronized Resultado eliminarLibro(Long id) {
        LibroSim l = libro(id);
        if (l == null) return err("No se encontró el libro.");
        int n = ejemplaresDe(l.id);
        if (n > 0) return err("«" + l.titulo + "» tiene " + n + " ejemplares registrados; no se puede eliminar.");
        libros.remove(l);
        return ok("«" + l.titulo + "» se eliminó del catálogo.");
    }

    // ============================================================== EDITORIALES
    public synchronized List<Editorial> editoriales() {
        return editoriales.stream().sorted(Comparator.comparing((EditorialSim e) -> e.nombre, String.CASE_INSENSITIVE_ORDER))
                .map(e -> new Editorial(e.id, e.nombre, (int) libros.stream().filter(l -> l.editorialId == e.id).count())).toList();
    }

    public synchronized Resultado guardarEditorial(Long id, String nombre) {
        String n = limpio(nombre);
        if (n.isEmpty()) return err("Escribe el nombre de la editorial.");
        if (n.length() > 150) return err("El nombre es demasiado largo (máximo 150 caracteres).");
        if (editoriales.stream().anyMatch(e -> e.nombre.equalsIgnoreCase(n) && (id == null || e.id != id))) {
            return err("Ya existe una editorial con ese nombre.");
        }
        if (id == null) {
            editoriales.add(new EditorialSim(sigEditorial++, n));
            return ok("La editorial «" + n + "» quedó registrada.");
        }
        EditorialSim e = editoriales.stream().filter(x -> x.id == id).findFirst().orElse(null);
        if (e == null) return err("No se encontró la editorial.");
        e.nombre = n;
        return ok("La editorial se actualizó correctamente.");
    }

    public synchronized Resultado eliminarEditorial(Long id) {
        EditorialSim e = editorial(id);
        if (e == null) return err("No se encontró la editorial.");
        long n = libros.stream().filter(l -> l.editorialId == e.id).count();
        if (n > 0) return err("«" + e.nombre + "» tiene " + n + " libros asociados; no se puede eliminar.");
        editoriales.remove(e);
        return ok("La editorial «" + e.nombre + "» se eliminó.");
    }

    // ================================================================== AUTORES
    public synchronized List<Autor> autores() {
        return autores.stream().sorted(Comparator.comparing((AutorSim a) -> !a.anonimo)
                        .thenComparing(a -> a.nombre, String.CASE_INSENSITIVE_ORDER))
                .map(a -> new Autor(a.id, a.nombre, a.anonimo, (int) libros.stream().filter(l -> l.autores.contains(a.id)).count())).toList();
    }

    public synchronized Resultado guardarAutor(Long id, String nombre) {
        String n = limpio(nombre);
        if (n.isEmpty()) return err("Escribe el nombre del autor.");
        if (n.length() > 150) return err("El nombre es demasiado largo (máximo 150 caracteres).");
        if (n.equalsIgnoreCase(ANONIMO)) return err("«" + ANONIMO + "» es un registro del sistema para obras sin autor.");
        if (autores.stream().anyMatch(a -> a.nombre.equalsIgnoreCase(n) && (id == null || a.id != id))) {
            return err("Ya existe un autor con ese nombre.");
        }
        if (id == null) {
            autores.add(new AutorSim(sigAutor++, n, false));
            return ok("El autor «" + n + "» quedó registrado.");
        }
        AutorSim a = autor(id);
        if (a == null) return err("No se encontró el autor.");
        if (a.anonimo) return err("«" + ANONIMO + "» es un registro del sistema y no se puede editar.");
        a.nombre = n;
        return ok("El autor se actualizó correctamente.");
    }

    public synchronized Resultado eliminarAutor(Long id) {
        AutorSim a = autor(id);
        if (a == null) return err("No se encontró el autor.");
        if (a.anonimo) return err("«" + ANONIMO + "» es un registro del sistema y no se puede eliminar.");
        long n = libros.stream().filter(l -> l.autores.contains(a.id)).count();
        if (n > 0) return err("«" + a.nombre + "» tiene " + n + " libros asociados; no se puede eliminar.");
        autores.remove(a);
        return ok("El autor «" + a.nombre + "» se eliminó.");
    }

    // ============================================================== UBICACIONES
    public synchronized List<Ubicacion> ubicaciones() {
        return ubicaciones.stream().sorted(Comparator.comparing((UbicSim u) -> u.estanteria))
                .map(u -> new Ubicacion(u.id, u.estanteria, u.seccion, (int) ejemplares.stream().filter(e -> e.ubicacionId() == u.id).count())).toList();
    }

    public synchronized List<String> secciones() {
        return ubicaciones.stream().map(u -> u.seccion).distinct().sorted().collect(Collectors.toList());
    }

    public synchronized Resultado guardarUbicacion(Long id, String estanteria, String seccion) {
        String e = limpio(estanteria).toUpperCase(ES);
        String s = limpio(seccion);
        if (e.isEmpty() || s.isEmpty()) return err("Indica la estantería y la sección.");
        if (e.length() > 30 || s.length() > 60) return err("La estantería admite hasta 30 caracteres y la sección hasta 60.");
        if (ubicaciones.stream().anyMatch(u -> u.estanteria.equalsIgnoreCase(e) && u.seccion.equalsIgnoreCase(s) && (id == null || u.id != id))) {
            return err("Esa estantería ya existe en esa sección.");
        }
        if (id == null) {
            ubicaciones.add(new UbicSim(sigUbicacion++, e, s));
            return ok("La ubicación " + e + " · " + s + " quedó registrada.");
        }
        UbicSim u = ubicaciones.stream().filter(x -> x.id == id).findFirst().orElse(null);
        if (u == null) return err("No se encontró la ubicación.");
        u.estanteria = e;
        u.seccion = s;
        return ok("La ubicación se actualizó correctamente.");
    }

    public synchronized Resultado eliminarUbicacion(Long id) {
        UbicSim u = ubicaciones.stream().filter(x -> x.id == id).findFirst().orElse(null);
        if (u == null) return err("No se encontró la ubicación.");
        long n = ejemplares.stream().filter(e -> e.ubicacionId() == u.id).count();
        if (n > 0) return err("En " + u.estanteria + " · " + u.seccion + " hay " + n + " ejemplares; no se puede eliminar.");
        ubicaciones.remove(u);
        return ok("La ubicación se eliminó.");
    }

    // ------------------------------------------------------------------ helpers
    private Libro aDto(LibroSim l) {
        int total = ejemplaresDe(l.id);
        int disp = (int) ejemplares.stream().filter(e -> e.libroId() == l.id && "DISPONIBLE".equals(e.estado())).count();
        String nombres = l.autores.stream().map(a -> autor(a).nombre).collect(Collectors.joining(", "));
        return new Libro(l.id, l.isbn, l.titulo, l.editorialId, editorial(l.editorialId).nombre, nombres, List.copyOf(l.autores),
                l.paginas, "FISICO".equals(l.formato), l.formato, l.portada, l.archivo, disp, total, l.tono);
    }

    private int ejemplaresDe(long libroId) {
        return (int) ejemplares.stream().filter(e -> e.libroId() == libroId).count();
    }

    private int contar(String estado) {
        return (int) ejemplares.stream().filter(e -> estado.equals(e.estado())).count();
    }

    private LibroSim libro(long id) {
        return libros.stream().filter(l -> l.id == id).findFirst().orElse(null);
    }

    private EditorialSim editorial(long id) {
        return editoriales.stream().filter(e -> e.id == id).findFirst().orElse(null);
    }

    private AutorSim autor(long id) {
        return autores.stream().filter(a -> a.id == id).findFirst().orElse(null);
    }

    private static String limpio(String s) {
        return s == null ? "" : s.trim();
    }

    private static Resultado ok(String m) {
        return new Resultado(true, m);
    }

    private static Resultado err(String m) {
        return new Resultado(false, m);
    }
}