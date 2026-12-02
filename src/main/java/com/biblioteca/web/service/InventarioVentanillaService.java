package com.biblioteca.web.service;

import java.time.LocalDateTime;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.biblioteca.web.dto.EjemplarRecepcionDto;
import com.biblioteca.web.dto.LibroFormDto;
import com.biblioteca.web.dto.LibroRecepcionDto;
import com.biblioteca.web.dto.ResumenEjemplaresDto;
import com.biblioteca.web.dto.ResumenLibrosDto;
import com.biblioteca.web.entity.Autor;
import com.biblioteca.web.entity.Editorial;
import com.biblioteca.web.entity.Ejemplar;
import com.biblioteca.web.entity.Libro;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.repository.AutorRepository;
import com.biblioteca.web.repository.EditorialRepository;
import com.biblioteca.web.repository.EjemplarRepository;
import com.biblioteca.web.repository.LibroRepository;
import com.biblioteca.web.repository.UbicacionRepository;
import com.biblioteca.web.repository.UsuarioRepository;
import com.biblioteca.web.security.UsuarioActual;

/**
 * Inventario en ventanilla, con datos reales: alta de libros y alta de ejemplares.
 * Sigue el modelo: libro (título, ISBN, páginas, portada) 1 → N ejemplar (código de barras, ubicación, estado).
 * Usa las mismas tablas que ve el Lector, así las dos pantallas siempre muestran los mismos libros.
 */
@Service
@Transactional(readOnly = true)
public class InventarioVentanillaService {

    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", ES);
    private static final Pattern CODIGO = Pattern.compile("^[A-Z0-9-]{3,30}$");
    private static final int TONOS = 6;                   // colores de tapa de ventanilla.css: icover--1 ... icover--6

    public record Resultado(boolean ok, String mensaje, LibroRecepcionDto libro) {
    }

    /** Estantería + sección (tabla ubicacion), para el selector del formulario de ejemplares. */
    public record Ubicacion(Long id, String estanteria, String seccion) {
        public String texto() {
            return estanteria + " · " + seccion;
        }
    }

    private final UsuarioActual usuarioActual;
    private final UsuarioRepository usuarios;
    private final LibroRepository libros;
    private final EjemplarRepository ejemplares;
    private final EditorialRepository editoriales;
    private final AutorRepository autores;
    private final UbicacionRepository ubicaciones;
    private final CatalogoService catalogo;
    private final FilaReservasService fila;
    private final ArchivosService archivos;

    public InventarioVentanillaService(UsuarioActual usuarioActual, UsuarioRepository usuarios, LibroRepository libros,
                                       EjemplarRepository ejemplares, EditorialRepository editoriales,
                                       AutorRepository autores, UbicacionRepository ubicaciones,
                                       CatalogoService catalogo, FilaReservasService fila, ArchivosService archivos) {
        this.usuarioActual = usuarioActual;
        this.usuarios = usuarios;
        this.libros = libros;
        this.ejemplares = ejemplares;
        this.editoriales = editoriales;
        this.autores = autores;
        this.ubicaciones = ubicaciones;
        this.catalogo = catalogo;
        this.fila = fila;
        this.archivos = archivos;
    }

    /** Regla del plazo según páginas: hasta 200 → 7 días · 201 a 400 → 14 días · más de 400 → 21 días. */
    public static int plazoDias(int paginas) {
        return PrestamoVentanillaService.plazoDias(paginas);
    }

    // ================================================================== LIBROS
    public ResumenLibrosDto resumenLibros() {
        List<LibroRecepcionDto> todos = libros(null, null);
        int fisicos = (int) todos.stream().filter(LibroRecepcionDto::fisico).count();
        int agotados = (int) todos.stream().filter(l -> l.fisico() && l.total() > 0 && l.disponibles() == 0).count();
        return new ResumenLibrosDto(todos.size(), fisicos, todos.size() - fisicos, agotados);
    }

    /** formato: "FISICO", "EN_LINEA" o null (todos). q busca en título, autores, editorial, categoría e ISBN. */
    public List<LibroRecepcionDto> libros(String q, String formato) {
        String texto = CatalogoService.normalizar(q);
        String isbnBuscado = VentanillaApoyo.soloIsbn(q);
        Map<Long, int[]> stock = catalogo.stockPorLibro();

        return libros.findConAutoresByOrderByIdDesc().stream()
                .filter(l -> formato == null || formato.isBlank() || l.getFormato().name().equals(formato))
                .filter(l -> texto.isEmpty()
                        || CatalogoService.normalizar(l.getTitulo() + " " + CatalogoService.autores(l.getAutores()) + " "
                                + editorial(l) + " " + l.getCategoria() + " " + (l.getIsbn() == null ? "" : l.getIsbn()))
                                .contains(texto)
                        // el ISBN también se encuentra si lo escriben o escanean sin guiones
                        || (isbnBuscado.length() >= 4 && l.getIsbn() != null
                                && VentanillaApoyo.soloIsbn(l.getIsbn()).contains(isbnBuscado)))
                .map(l -> aDto(l, stock))
                .toList();
    }

    /** Una opción de las listas del formulario (editorial o autor). anonimo solo aplica a los autores. */
    public record Opcion(Long id, String nombre, boolean anonimo) {
    }

    /** Editoriales registradas en la base (tabla editorial), para el selector del formulario. */
    public List<Opcion> editoriales() {
        return editoriales.findAllByOrderByNombreAsc().stream()
                .map(e -> new Opcion(e.getId(), e.getNombre(), false)).toList();
    }

    /** Autores registrados en la base (tabla autor): primero «Autor Anónimo», luego por orden alfabético. */
    public List<Opcion> autores() {
        return autores.findAll().stream()
                .map(a -> new Opcion(a.getId(), a.getNombre(), a.isEsAnonimo()))
                .sorted(Comparator.comparing((Opcion o) -> !o.anonimo())
                        .thenComparing(o -> CatalogoService.normalizar(o.nombre())))
                .toList();
    }

    /** Categorías que ya se usan en el catálogo, para sugerirlas en el formulario. */
    public List<String> categorias() {
        return libros.findConAutoresByOrderByIdDesc().stream().map(Libro::getCategoria).distinct().sorted().toList();
    }

    /**
     * Alta de libro. Valida las reglas del documento: ISBN en los físicos, archivo en los libros en línea,
     * portada obligatoria y "Autor Anónimo" cuando la obra no tiene autor.
     * La editorial y los autores se ELIGEN de los que ya existen en la base; solo si falta alguno se escribe
     * su nombre y se crea junto con el libro, todo en una sola transacción.
     */
    @Transactional
    public Resultado registrarLibro(LibroFormDto f, MultipartFile portada, MultipartFile archivo) {
        String titulo = limpio(f.getTitulo());
        // Editorial: la elegida de la lista, o una nueva (editorialId = 0 o vacío + nombre escrito)
        boolean editorialDeLista = f.getEditorialId() != null && f.getEditorialId() > 0;
        String nombreEditorial = editorialDeLista ? "" : limpio(f.getEditorial());
        String categoria = limpio(f.getCategoria());
        boolean fisico = !"EN_LINEA".equals(f.getFormato());

        if (titulo.isEmpty()) return error("Escribe el título del libro.");
        if (titulo.length() > 250) return error("El título es demasiado largo (máximo 250 caracteres).");
        // No se registra dos veces el mismo título en el mismo formato (sin distinguir mayúsculas, tildes ni espacios de más).
        // Sí se permite el mismo título una vez como físico y otra como libro en línea.
        Libro.Formato formatoElegido = fisico ? Libro.Formato.FISICO : Libro.Formato.EN_LINEA;
        String tituloNormal = tituloNormalizado(titulo);
        if (libros.findConAutoresByFormato(formatoElegido).stream()
                .anyMatch(l -> tituloNormalizado(l.getTitulo()).equals(tituloNormal))) {
            return error("Ya existe un libro " + (fisico ? "físico" : "en línea") + " con el título «" + titulo
                    + "». Si llegaron más copias, regístralas en Ejemplares; si es otra edición, distínguela en el título"
                    + " (por ejemplo: «" + titulo + " (edición ilustrada)»).");
        }
        Editorial editorialElegida = editorialDeLista ? editoriales.findById(f.getEditorialId()).orElse(null) : null;
        if (editorialDeLista && editorialElegida == null) return error("La editorial elegida ya no existe. Vuelve a elegirla.");
        // Editorial: obligatoria en libros físicos; en los libros en línea es opcional
        if (fisico && !editorialDeLista && nombreEditorial.isEmpty()) return error("Elige la editorial de la lista o escribe el nombre de la nueva.");
        if (nombreEditorial.length() > 150) return error("El nombre de la editorial es demasiado largo (máximo 150 caracteres).");
        if (categoria.isEmpty()) return error("Indica la categoría del libro (por ejemplo: Literatura, Historia, Ciencias).");
        if (categoria.length() > 60) return error("La categoría es demasiado larga (máximo 60 caracteres).");
        if (f.getAnio() != null && (f.getAnio() < 1 || f.getAnio() > Year.now().getValue())) {
            return error("El año de publicación no es válido.");
        }

        // Autores: los marcados en la lista + los nombres nuevos que se hayan escrito
        List<Autor> autoresMarcados = f.getAutorIds() == null ? List.of() : autores.findAllById(f.getAutorIds());
        List<String> autoresNuevos = f.getAutores() == null ? List.of()
                : Arrays.stream(f.getAutores().split(",")).map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
        if (autoresMarcados.isEmpty() && autoresNuevos.isEmpty()) {
            return error("Marca al menos un autor de la lista (o «Autor Anónimo» si la obra no tiene autor).");
        }
        if (autoresNuevos.stream().anyMatch(n -> n.length() > 150)) return error("El nombre de un autor es demasiado largo (máximo 150 caracteres).");
        boolean hayAnonimo = autoresMarcados.stream().anyMatch(Autor::isEsAnonimo);
        if (hayAnonimo && autoresMarcados.size() + autoresNuevos.size() > 1) {
            return error("«Autor Anónimo» es solo para obras sin autor: no se combina con otros autores.");
        }
        if (f.getPaginas() == null || f.getPaginas() <= 0) return error("Las páginas deben ser un número mayor que 0.");

        // ISBN: solo en libros físicos (en los libros en línea el campo está bloqueado y se ignora)
        String isbn = fisico ? VentanillaApoyo.soloIsbn(f.getIsbn()) : "";
        if (fisico && isbn.isEmpty()) return error("Todo libro físico necesita su ISBN.");
        if (!isbn.isEmpty()) {
            if (!isbn.matches("^\\d{13}$") && !isbn.matches("^\\d{9}[\\dX]$")) return error("El ISBN debe tener 10 o 13 dígitos.");
            if (libros.buscarPorIsbnSinGuiones(isbn).isPresent()) return error("Ya existe un libro con ese ISBN.");
        }

        if (vacio(portada)) return error("La portada es obligatoria: sube la foto (vuelve a elegirla si ya la habías subido).");
        if (!archivos.esImagen(portada)) return error("La portada debe ser una imagen JPG, PNG, WEBP o GIF.");
        if (!fisico && vacio(archivo)) return error("Un libro en línea necesita su archivo (PDF o EPUB).");
        if (!fisico && !archivos.esDocumento(archivo)) return error("El archivo del libro debe ser PDF o EPUB.");

        // Primero los archivos al disco; si después falla la base, se borran para no dejar archivos sueltos
        String portadaUrl = archivos.guardarPortada(portada);
        String archivoUrl = fisico ? null : archivos.guardarDocumento(archivo);
        try {
            Libro libro = new Libro();
            libro.setTitulo(titulo);
            libro.setIsbn(isbn.isEmpty() ? null : isbn);
            libro.setEditorial(editorialDeLista ? editorialElegida
                    : (nombreEditorial.isEmpty() ? null : editorialDe(nombreEditorial)));
            libro.setPaginas(f.getPaginas());
            libro.setFormato(fisico ? Libro.Formato.FISICO : Libro.Formato.EN_LINEA);
            libro.setCategoria(categoria);
            libro.setAnioPublicacion(f.getAnio());
            libro.setPortadaUrl(portadaUrl);
            libro.setArchivoUrl(archivoUrl);
            libro.setAutores(autoresDe(autoresMarcados, autoresNuevos));
            libros.saveAndFlush(libro);

            String plazo = fisico ? " Plazo de préstamo: " + plazoDias(libro.getPaginas()) + " días. Ahora registra sus ejemplares."
                                  : " Ya se puede leer en la Biblioteca digital.";
            return new Resultado(true, "«" + titulo + "» quedó registrado en el catálogo." + plazo, aDto(libro, Map.of()));
        } catch (RuntimeException e) {
            archivos.borrar(portadaUrl);
            archivos.borrar(archivoUrl);
            throw e;
        }
    }

    /** La editorial con ese nombre; si no existe, se crea. */
    private Editorial editorialDe(String nombre) {
        return editoriales.findFirstByNombreIgnoreCase(nombre).orElseGet(() -> {
            Editorial e = new Editorial();
            e.setNombre(nombre);
            return editoriales.save(e);
        });
    }

    /**
     * Los autores del libro: los marcados en la lista + los escritos como nuevos.
     * Si un nombre "nuevo" ya existía en la base (aunque cambien mayúsculas), se reutiliza: no se duplica.
     */
    private Set<Autor> autoresDe(List<Autor> marcados, List<String> nuevos) {
        Map<Long, Autor> porId = new LinkedHashMap<>();
        marcados.forEach(a -> porId.put(a.getId(), a));
        for (Autor a : creados(nuevos)) {
            porId.put(a.getId(), a);
        }
        return new HashSet<>(porId.values());
    }

    private List<Autor> creados(List<String> nombres) {
        List<Autor> conjunto = new ArrayList<>();
        for (String nombre : nombres) {
            conjunto.add(autores.findFirstByNombreIgnoreCase(nombre).orElseGet(() -> {
                Autor a = new Autor();
                a.setNombre(nombre);
                return autores.save(a);
            }));
        }
        return conjunto;
    }

    // ============================================================== EJEMPLARES
    public ResumenEjemplaresDto resumenEjemplares() {
        return new ResumenEjemplaresDto((int) ejemplares.count(),
                (int) ejemplares.countByEstado(Ejemplar.Estado.DISPONIBLE),
                (int) ejemplares.countByEstado(Ejemplar.Estado.PRESTADO),
                (int) ejemplares.countByEstado(Ejemplar.Estado.DANADO));
    }

    /** estado: DISPONIBLE | PRESTADO | DANADO | null (todos). q busca en código, título y autores. */
    public List<EjemplarRecepcionDto> ejemplares(String q, String estado) {
        String texto = CatalogoService.normalizar(q);
        return ejemplares.findConTodoByOrderByFechaIngresoDesc().stream()
                .filter(e -> estado == null || estado.isBlank() || e.getEstado().name().equals(estado))
                .filter(e -> texto.isEmpty() || CatalogoService.normalizar(e.getCodigoBarras() + " "
                        + e.getLibro().getTitulo() + " " + CatalogoService.autores(e.getLibro().getAutores())).contains(texto))
                .map(this::aDto)
                .toList();
    }

    /** Solo los libros FÍSICOS tienen ejemplares (para el selector del formulario). */
    public List<LibroRecepcionDto> librosFisicos() {
        return libros(null, "FISICO").stream().sorted(Comparator.comparing(l -> CatalogoService.normalizar(l.titulo()))).toList();
    }

    public List<Ubicacion> ubicaciones() {
        return ubicaciones.findAll().stream()
                .map(u -> new Ubicacion(u.getId(), u.getEstanteria(), u.getSeccion()))
                .sorted(Comparator.comparing(Ubicacion::estanteria).thenComparing(Ubicacion::seccion))
                .toList();
    }

    /**
     * Alta de ejemplar: queda DISPONIBLE y registrado a nombre de la recepcionista de la sesión, con fecha y hora.
     * Si ese título tenía lectores esperando, la copia nueva se aparta para el primero de la fila.
     */
    @Transactional
    public Resultado registrarEjemplar(Long libroId, String codigo, Long ubicacionId) {
        if (libroId == null) return error("Elige el libro al que pertenece la copia.");
        Libro libro = libros.bloquearPorId(libroId).orElse(null);        // se toma el libro: su fila no cambia mientras tanto
        if (libro == null) return error("No se encontró el libro elegido.");
        if (libro.getFormato() != Libro.Formato.FISICO) return error("Solo los libros físicos tienen ejemplares; los libros en línea no llevan copias.");

        String cod = limpio(codigo).toUpperCase(ES);
        if (cod.isEmpty()) return error("Escanea o escribe el código de barras de la copia.");
        if (!CODIGO.matcher(cod).matches()) return error("El código solo puede tener letras, números y guiones (de 3 a 30 caracteres).");
        if (ejemplares.findByCodigoBarras(cod).isPresent()) return error("El código " + cod + " ya está registrado en otro ejemplar.");

        com.biblioteca.web.entity.Ubicacion ubicacion = ubicacionId == null ? null : ubicaciones.findById(ubicacionId).orElse(null);
        if (ubicacion == null) return error("Elige la estantería donde se guardará.");

        Ejemplar e = new Ejemplar();
        e.setLibro(libro);
        e.setCodigoBarras(cod);
        e.setUbicacion(ubicacion);
        e.setRegistradoPor(usuarios.getReferenceById(usuarioActual.id()));   // auditoría: quién lo registró
        e.setEstado(Ejemplar.Estado.DISPONIBLE);
        ejemplares.saveAndFlush(e);

        List<Reserva> lesToco = fila.avanzarYListar(libroId);
        LibroRecepcionDto dto = aDto(libro, catalogo.stockPorLibro());
        String mensaje = "Ejemplar " + cod + " registrado: «" + libro.getTitulo() + "» en "
                + ubicacion.getEstanteria() + " · " + ubicacion.getSeccion() + ".";
        if (!lesToco.isEmpty()) {
            mensaje += " Había fila de espera: apártalo para «" + VentanillaApoyo.nombre(lesToco.get(0).getUsuario())
                    + "», que tiene 24 horas para recogerlo.";
        } else {
            mensaje += " Disponibles ahora: " + dto.disponibles() + " de " + dto.total() + ".";
        }
        return new Resultado(true, mensaje, dto);
    }

    /** Copias de un título, ordenadas por código (para la consulta de catálogo). */
    public List<EjemplarRecepcionDto> ejemplaresDeLibro(long libroId) {
        return ejemplares.findConTodoByLibroIdOrderByCodigoBarrasAsc(libroId).stream().map(this::aDto).toList();
    }

    // ------------------------------------------------------------------ helpers
    /** stock: por libro, [0] = copias que se pueden ofrecer ahora, [1] = copias totales sin las dañadas. */
    private LibroRecepcionDto aDto(Libro l, Map<Long, int[]> stock) {
        int[] s = stock.getOrDefault(l.getId(), new int[] { 0, 0 });
        return new LibroRecepcionDto(l.getId(), l.getTitulo(), CatalogoService.autores(l.getAutores()), editorial(l),
                l.getIsbn(), l.getPaginas(), l.getFormato() == Libro.Formato.FISICO, plazoDias(l.getPaginas()),
                s[0], s[1], (int) (l.getId() % TONOS) + 1, l.getPortadaUrl());
    }

    private EjemplarRecepcionDto aDto(Ejemplar e) {
        return new EjemplarRecepcionDto(e.getId(), e.getCodigoBarras(), e.getLibro().getTitulo(),
                CatalogoService.autores(e.getLibro().getAutores()),
                e.getUbicacion().getEstanteria() + " · " + e.getUbicacion().getSeccion(), e.getEstado().name(),
                VentanillaApoyo.nombre(e.getRegistradoPor()), FECHA_HORA.format(e.getFechaIngreso()).replace(".", ""));
    }

    private static String editorial(Libro l) {
        return l.getEditorial() == null ? "" : l.getEditorial().getNombre();
    }

    /** El título sin mayúsculas, tildes ni espacios repetidos: así "Cien  Años de soledad" y "cien años de soledad" son el mismo. */
    private static String tituloNormalizado(String titulo) {
        return CatalogoService.normalizar(titulo).replaceAll("\\s+", " ");
    }

    private static String limpio(String texto) {
        return texto == null ? "" : texto.trim();
    }

    private static boolean vacio(MultipartFile f) {
        return f == null || f.isEmpty();
    }

    private Resultado error(String msg) {
        return new Resultado(false, msg, null);
    }
}
