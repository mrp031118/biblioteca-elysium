package com.biblioteca.web.service;

import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.AdminCatalogoDto;
import com.biblioteca.web.dto.AdminCatalogoDto.LibroForm;
import com.biblioteca.web.dto.AdminCatalogoDto.Resultado;
import com.biblioteca.web.dto.AdminCatalogoDto.ResumenCatalogo;
import com.biblioteca.web.dto.AdminCatalogoDto.ResumenEjemplares;
import com.biblioteca.web.dto.AdminCatalogoDto.Stock;
import com.biblioteca.web.entity.Autor;
import com.biblioteca.web.entity.Editorial;
import com.biblioteca.web.entity.Ejemplar;
import com.biblioteca.web.entity.Libro;
import com.biblioteca.web.entity.Ubicacion;
import com.biblioteca.web.repository.AutorRepository;
import com.biblioteca.web.repository.EditorialRepository;
import com.biblioteca.web.repository.EjemplarRepository;
import com.biblioteca.web.repository.HistorialLecturaRepository;
import com.biblioteca.web.repository.LibroRepository;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.ReservaRepository;
import com.biblioteca.web.repository.UbicacionRepository;

/**
 * Gestión de catálogo del Administrador, con datos reales: libros, ejemplares, editoriales, autores y ubicaciones.
 * Es donde se CORRIGE lo que se registró mal en ventanilla (la recepcionista solo da de alta).
 *
 * Reglas para que una corrección no rompa nada:
 *  - Libro:      no se pasa a «En línea» si ya tiene ejemplares; no se elimina si tiene ejemplares, reservas o lecturas.
 *  - Ejemplar:   el estado PRESTADO solo cambia en ventanilla (al devolver); no se elimina si alguna vez se prestó;
 *                no se retira (dañado o eliminado) una copia que está apartada para una reserva.
 *  - Editorial, autor y ubicación: no se eliminan si algún libro o ejemplar los usa.
 *
 * Los nombres AdminCatalogoDto.Libro, .Autor, etc. son lo que ve la pantalla; Libro, Autor, etc. son las tablas.
 */
@Service
@Transactional(readOnly = true)
public class AdminCatalogoService {

    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", ES);
    private static final Pattern CODIGO = Pattern.compile("^[A-Z0-9-]{3,30}$");
    private static final String ANONIMO = "Autor Anónimo";
    private static final int TONOS = 6;                   // colores de tapa: adm-cover--1 ... adm-cover--6

    private final LibroRepository libros;
    private final EjemplarRepository ejemplares;
    private final EditorialRepository editoriales;
    private final AutorRepository autores;
    private final UbicacionRepository ubicaciones;
    private final ReservaRepository reservas;
    private final PrestamoRepository prestamos;
    private final HistorialLecturaRepository lecturas;
    private final CatalogoService catalogo;
    private final FilaReservasService fila;

    public AdminCatalogoService(LibroRepository libros, EjemplarRepository ejemplares, EditorialRepository editoriales,
                                AutorRepository autores, UbicacionRepository ubicaciones, ReservaRepository reservas,
                                PrestamoRepository prestamos, HistorialLecturaRepository lecturas,
                                CatalogoService catalogo, FilaReservasService fila) {
        this.libros = libros;
        this.ejemplares = ejemplares;
        this.editoriales = editoriales;
        this.autores = autores;
        this.ubicaciones = ubicaciones;
        this.reservas = reservas;
        this.prestamos = prestamos;
        this.lecturas = lecturas;
        this.catalogo = catalogo;
        this.fila = fila;
    }

    // ================================================================== LIBROS
    public ResumenCatalogo resumen() {
        List<AdminCatalogoDto.Libro> todos = libros(null, null);
        return new ResumenCatalogo(todos.size(), (int) ejemplares.countByEstado(Ejemplar.Estado.DISPONIBLE),
                (int) todos.stream().filter(AdminCatalogoDto.Libro::agotado).count());
    }

    /** Conteo global de ejemplares por estado (para la dona del panel). */
    public Stock stock() {
        return new Stock((int) ejemplares.count(), (int) ejemplares.countByEstado(Ejemplar.Estado.DISPONIBLE),
                (int) ejemplares.countByEstado(Ejemplar.Estado.PRESTADO), (int) ejemplares.countByEstado(Ejemplar.Estado.DANADO));
    }

    /** formato: FISICO | EN_LINEA | null. q busca en título, autores, editorial, categoría e ISBN. */
    public List<AdminCatalogoDto.Libro> libros(String q, String formato) {
        String texto = CatalogoService.normalizar(q);
        String isbnBuscado = VentanillaApoyo.soloIsbn(q);
        Map<Long, int[]> stock = catalogo.stockPorLibro();
        Map<Long, Integer> prestados = prestadosPorLibro();

        return libros.findConAutoresByOrderByIdDesc().stream()
                .filter(l -> formato == null || formato.isBlank() || l.getFormato().name().equals(formato))
                .filter(l -> texto.isEmpty()
                        || CatalogoService.normalizar(l.getTitulo() + " " + CatalogoService.autores(l.getAutores()) + " "
                                + nombreEditorial(l) + " " + l.getCategoria() + " " + (l.getIsbn() == null ? "" : l.getIsbn()))
                                .contains(texto)
                        || (isbnBuscado.length() >= 4 && l.getIsbn() != null
                                && VentanillaApoyo.soloIsbn(l.getIsbn()).contains(isbnBuscado)))
                .map(l -> aDto(l, stock, prestados.getOrDefault(l.getId(), 0)))
                .toList();
    }

    /** Copias PRESTADO de cada libro (ahora mismo). */
    private Map<Long, Integer> prestadosPorLibro() {
        Map<Long, Integer> m = new HashMap<>();
        for (Object[] f : ejemplares.contarPorLibroYEstado()) {
            if (f[1] == Ejemplar.Estado.PRESTADO) {
                m.put((Long) f[0], ((Number) f[2]).intValue());
            }
        }
        return m;
    }

    /** Categorías que ya se usan, para sugerirlas en el formulario. */
    public List<String> categorias() {
        return libros.findConAutoresByOrderByIdDesc().stream().map(Libro::getCategoria).distinct().sorted().toList();
    }

    /** Crea o corrige un libro (f.id vacío = crear). */
    @Transactional
    public Resultado guardarLibro(LibroForm f) {
        String titulo = limpio(f.getTitulo());
        boolean fisico = !"EN_LINEA".equals(f.getFormato());
        Libro.Formato formato = fisico ? Libro.Formato.FISICO : Libro.Formato.EN_LINEA;

        if (titulo.isEmpty()) return err("Escribe el título del libro.");
        if (titulo.length() > 250) return err("El título es demasiado largo (máximo 250 caracteres).");

        Libro existente = null;
        if (f.getId() != null) {
            existente = libros.bloquearPorId(f.getId()).orElse(null);      // nadie más lo toca mientras se corrige
            if (existente == null) return err("No se encontró el libro que intentas editar.");
            long prestadas = ejemplares.countByLibroIdAndEstado(existente.getId(), Ejemplar.Estado.PRESTADO);
            if (prestadas > 0) {
                return err("«" + existente.getTitulo() + "» tiene " + prestadas + (prestadas == 1 ? " copia prestada" : " copias prestadas")
                        + " en este momento; no se puede editar hasta que la devuelvan.");
            }
            if (!fisico && existente.getFormato() == Libro.Formato.FISICO && ejemplares.countByLibroId(existente.getId()) > 0) {
                return err("No puedes pasar a «En línea» un libro que ya tiene ejemplares registrados.");
            }
        }
        final Long idPropio = existente == null ? null : existente.getId();

        // Mismo título en el mismo formato = duplicado (sin distinguir mayúsculas, tildes ni espacios de más)
        String tituloNormal = normalTitulo(titulo);
        if (libros.findConAutoresByFormato(formato).stream()
                .anyMatch(l -> !l.getId().equals(idPropio) && normalTitulo(l.getTitulo()).equals(tituloNormal))) {
            return err("Ya existe otro libro " + (fisico ? "físico" : "en línea") + " con el título «" + titulo + "».");
        }

        // Editorial: obligatoria en libros físicos; en los libros en línea es opcional
        Editorial editorial = f.getEditorialId() == null ? null : editoriales.findById(f.getEditorialId()).orElse(null);
        if (f.getEditorialId() != null && editorial == null) return err("La editorial elegida ya no existe. Vuelve a elegirla.");
        if (fisico && editorial == null) return err("Elige la editorial (es obligatoria en libros físicos).");

        List<Long> ids = f.getAutores() == null ? List.of() : f.getAutores().stream().distinct().toList();
        List<Autor> elegidos = autores.findAllById(ids);
        if (elegidos.isEmpty() || elegidos.size() != ids.size()) {
            return err("Elige al menos un autor (o «Autor Anónimo» si la obra no tiene).");
        }
        if (elegidos.size() > 1 && elegidos.stream().anyMatch(Autor::isEsAnonimo)) {
            return err("«Autor Anónimo» no se combina con otros autores.");
        }

        if (f.getPaginas() == null || f.getPaginas() <= 0) return err("Las páginas deben ser un número mayor que 0.");

        String categoria = limpio(f.getCategoria());
        if (categoria.isEmpty()) return err("Indica la categoría del libro (por ejemplo: Literatura, Historia, Ciencias).");
        if (categoria.length() > 60) return err("La categoría es demasiado larga (máximo 60 caracteres).");
        if (f.getAnio() != null && (f.getAnio() < 1 || f.getAnio() > Year.now().getValue())) {
            return err("El año de publicación no es válido.");
        }

        // ISBN: solo en libros físicos (en los libros en línea el campo está bloqueado y se ignora)
        String isbn = fisico ? VentanillaApoyo.soloIsbn(f.getIsbn()) : "";
        if (fisico && isbn.isEmpty()) return err("Todo libro físico necesita su ISBN.");
        if (!isbn.isEmpty()) {
            if (!isbn.matches("^\\d{13}$") && !isbn.matches("^\\d{9}[\\dX]$")) return err("El ISBN debe tener 10 o 13 dígitos.");
            Libro conEseIsbn = libros.buscarPorIsbnSinGuiones(isbn).orElse(null);
            if (conEseIsbn != null && !conEseIsbn.getId().equals(idPropio)) return err("Ya existe otro libro con ese ISBN.");
        }

        String portada = limpio(f.getPortadaUrl());
        if (portada.isEmpty()) return err("La portada es obligatoria: indica su URL o ruta.");
        if (portada.length() > 300) return err("La URL de la portada es demasiado larga (máximo 300 caracteres).");
        String archivo = limpio(f.getArchivoUrl());
        if (!fisico && archivo.isEmpty()) return err("Un libro en línea necesita la URL de su archivo.");
        if (archivo.length() > 300) return err("La URL del archivo es demasiado larga (máximo 300 caracteres).");

        Libro libro = existente == null ? new Libro() : existente;
        libro.setTitulo(titulo);
        libro.setIsbn(isbn.isEmpty() ? null : isbn);
        libro.setFormato(formato);
        libro.setEditorial(editorial);
        libro.setPaginas(f.getPaginas());
        libro.setCategoria(categoria);
        libro.setAnioPublicacion(f.getAnio());
        libro.setPortadaUrl(portada);
        libro.setArchivoUrl(fisico ? null : archivo);
        libro.setAutores(new HashSet<>(elegidos));
        libros.saveAndFlush(libro);

        return ok(existente == null ? "«" + titulo + "» quedó registrado en el catálogo."
                                    : "«" + titulo + "» se actualizó correctamente.");
    }

    /** Elimina un libro registrado por error. Solo si todavía no tiene ejemplares, reservas ni lecturas. */
    @Transactional
    public Resultado eliminarLibro(Long id) {
        Libro l = id == null ? null : libros.bloquearPorId(id).orElse(null);
        if (l == null) return err("No se encontró el libro.");
        long copias = ejemplares.countByLibroId(l.getId());
        if (copias > 0) {
            return err("«" + l.getTitulo() + "» tiene " + copias + (copias == 1 ? " ejemplar registrado" : " ejemplares registrados")
                    + "; no se puede eliminar. Elimina primero sus ejemplares (si nunca se prestaron).");
        }
        if (reservas.countByLibroId(l.getId()) > 0) {
            return err("«" + l.getTitulo() + "» tiene reservas en su historial; no se puede eliminar.");
        }
        if (lecturas.countByLibroId(l.getId()) > 0) {
            return err("«" + l.getTitulo() + "» ya fue leído o prestado; no se puede eliminar porque figura en el historial de los lectores.");
        }
        String titulo = l.getTitulo();
        libros.quitarDeFavoritos(l.getId());              // los "favoritos" son solo marcadores: se quitan con el libro
        libros.delete(l);
        libros.flush();
        return ok("«" + titulo + "» se eliminó del catálogo.");
    }

    // ============================================================== EJEMPLARES
    public ResumenEjemplares resumenEjemplares() {
        Stock s = stock();
        return new ResumenEjemplares(s.total(), s.disponibles(), s.prestados(), s.danados());
    }

    /** estado: DISPONIBLE | PRESTADO | DANADO | null (todos). q busca en código, título y autores. */
    public List<AdminCatalogoDto.Ejemplar> ejemplares(String q, String estado) {
        String texto = CatalogoService.normalizar(q);
        return ejemplares.findConTodoByOrderByFechaIngresoDesc().stream()
                .filter(e -> estado == null || estado.isBlank() || e.getEstado().name().equals(estado))
                .filter(e -> texto.isEmpty() || CatalogoService.normalizar(e.getCodigoBarras() + " "
                        + e.getLibro().getTitulo() + " " + CatalogoService.autores(e.getLibro().getAutores())).contains(texto))
                .map(e -> new AdminCatalogoDto.Ejemplar(e.getId(), e.getCodigoBarras(), e.getLibro().getId(),
                        e.getLibro().getTitulo(), CatalogoService.autores(e.getLibro().getAutores()),
                        e.getUbicacion().getId(), e.getUbicacion().getEstanteria() + " · " + e.getUbicacion().getSeccion(),
                        e.getEstado().name(), VentanillaApoyo.nombre(e.getRegistradoPor()),
                        FECHA_HORA.format(e.getFechaIngreso()).replace(".", ""),
                        (int) prestamos.countByEjemplarId(e.getId())))
                .toList();
    }

    /**
     * Corrige una copia: su código de barras, su estantería y su estado (DISPONIBLE o DANADO).
     * Una copia PRESTADO conserva ese estado: solo cambia cuando se registra su devolución en ventanilla.
     */
    @Transactional
    public Resultado guardarEjemplar(Long id, String codigo, Long ubicacionId, String estado) {
        Ejemplar e = id == null ? null : ejemplares.findById(id).orElse(null);
        if (e == null) return err("No se encontró el ejemplar.");
        if (e.getEstado() == Ejemplar.Estado.PRESTADO) {
            return err("La copia " + e.getCodigoBarras() + " está prestada; no se puede editar hasta que la devuelvan.");
        }
        Long libroId = e.getLibro().getId();
        libros.bloquearPorId(libroId);                    // se toma el libro: su fila de espera no cambia mientras tanto

        String cod = limpio(codigo).toUpperCase(ES);
        if (cod.isEmpty()) return err("Escribe el código de barras de la copia.");
        if (!CODIGO.matcher(cod).matches()) return err("El código solo puede tener letras, números y guiones (de 3 a 30 caracteres).");
        Ejemplar conEseCodigo = ejemplares.findByCodigoBarras(cod).orElse(null);
        if (conEseCodigo != null && !conEseCodigo.getId().equals(e.getId())) {
            return err("El código " + cod + " ya está registrado en otro ejemplar.");
        }

        Ubicacion ubicacion = ubicacionId == null ? null : ubicaciones.findById(ubicacionId).orElse(null);
        if (ubicacion == null) return err("Elige la estantería donde se guarda.");

        Ejemplar.Estado actual = e.getEstado();
        Ejemplar.Estado nuevo = actual;
        if ("DISPONIBLE".equals(estado)) {
            nuevo = Ejemplar.Estado.DISPONIBLE;
        } else if ("DANADO".equals(estado)) {
            nuevo = Ejemplar.Estado.DANADO;
        }
        if (actual == Ejemplar.Estado.PRESTADO) {
            nuevo = actual;                               // prestado: el estado no se toca desde aquí
        }
        if (actual == Ejemplar.Estado.DISPONIBLE && nuevo == Ejemplar.Estado.DANADO && fila.libres(libroId) == 0) {
            return err("Esa copia está apartada para un lector con reserva (tiene 24 horas para recogerla). "
                    + "Espera a que la recoja o a que venza la reserva antes de marcarla como dañada.");
        }

        e.setCodigoBarras(cod);
        e.setUbicacion(ubicacion);
        e.setEstado(nuevo);
        ejemplares.saveAndFlush(e);

        String extra = "";
        if (actual == Ejemplar.Estado.DANADO && nuevo == Ejemplar.Estado.DISPONIBLE) {
            // Vuelve al inventario: si había lectores esperando, se le aparta al primero
            if (!fila.avanzarYListar(libroId).isEmpty()) {
                extra = " Había fila de espera: quedó apartado para el primer lector (24 horas para recogerlo).";
            }
        }
        return ok("El ejemplar " + cod + " se actualizó correctamente." + extra);
    }

    /** Elimina una copia registrada por error. Solo si nunca se prestó y no está apartada para una reserva. */
    @Transactional
    public Resultado eliminarEjemplar(Long id) {
        Ejemplar e = id == null ? null : ejemplares.findById(id).orElse(null);
        if (e == null) return err("No se encontró el ejemplar.");
        Long libroId = e.getLibro().getId();
        libros.bloquearPorId(libroId);

        String cod = e.getCodigoBarras();
        if (e.getEstado() == Ejemplar.Estado.PRESTADO) return err("El ejemplar " + cod + " está prestado; no se puede eliminar.");
        long veces = prestamos.countByEjemplarId(e.getId());
        if (veces > 0) {
            return err("El ejemplar " + cod + " ya se prestó " + veces + (veces == 1 ? " vez" : " veces")
                    + "; no se puede eliminar porque figura en el historial. Si ya no sirve, márcalo como dañado.");
        }
        if (e.getEstado() == Ejemplar.Estado.DISPONIBLE && fila.libres(libroId) == 0) {
            return err("Esa copia está apartada para un lector con reserva; no se puede eliminar por ahora.");
        }
        ejemplares.delete(e);
        ejemplares.flush();
        return ok("El ejemplar " + cod + " se eliminó.");
    }

    // ============================================================== EDITORIALES
    public List<AdminCatalogoDto.Editorial> editoriales() {
        Map<Long, Integer> librosDe = new HashMap<>();
        for (Libro l : libros.findConAutoresByOrderByIdDesc()) {
            if (l.getEditorial() != null) {
                librosDe.merge(l.getEditorial().getId(), 1, Integer::sum);
            }
        }
        return editoriales.findAllByOrderByNombreAsc().stream()
                .map(e -> new AdminCatalogoDto.Editorial(e.getId(), e.getNombre(), librosDe.getOrDefault(e.getId(), 0)))
                .toList();
    }

    @Transactional
    public Resultado guardarEditorial(Long id, String nombre) {
        String n = limpio(nombre);
        if (n.isEmpty()) return err("Escribe el nombre de la editorial.");
        if (n.length() > 150) return err("El nombre es demasiado largo (máximo 150 caracteres).");
        Editorial repetida = editoriales.findFirstByNombreIgnoreCase(n).orElse(null);
        if (repetida != null && !repetida.getId().equals(id)) return err("Ya existe una editorial con ese nombre.");

        if (id == null) {
            Editorial nueva = new Editorial();
            nueva.setNombre(n);
            editoriales.save(nueva);
            return ok("La editorial «" + n + "» quedó registrada.");
        }
        Editorial e = editoriales.findById(id).orElse(null);
        if (e == null) return err("No se encontró la editorial.");
        e.setNombre(n);
        return ok("La editorial se actualizó correctamente.");
    }

    @Transactional
    public Resultado eliminarEditorial(Long id) {
        Editorial e = id == null ? null : editoriales.findById(id).orElse(null);
        if (e == null) return err("No se encontró la editorial.");
        long n = libros.countByEditorialId(e.getId());
        if (n > 0) return err("«" + e.getNombre() + "» tiene " + n + (n == 1 ? " libro asociado" : " libros asociados") + "; no se puede eliminar.");
        String nombre = e.getNombre();
        editoriales.delete(e);
        return ok("La editorial «" + nombre + "» se eliminó.");
    }

    // ================================================================== AUTORES
    public List<AdminCatalogoDto.Autor> autores() {
        Map<Long, Integer> librosDe = new HashMap<>();
        for (Libro l : libros.findConAutoresByOrderByIdDesc()) {
            for (Autor a : l.getAutores()) {
                librosDe.merge(a.getId(), 1, Integer::sum);
            }
        }
        return autores.findAll().stream()
                .sorted(Comparator.comparing((Autor a) -> !a.isEsAnonimo())
                        .thenComparing(a -> CatalogoService.normalizar(a.getNombre())))
                .map(a -> new AdminCatalogoDto.Autor(a.getId(), a.getNombre(), a.isEsAnonimo(), librosDe.getOrDefault(a.getId(), 0)))
                .toList();
    }

    @Transactional
    public Resultado guardarAutor(Long id, String nombre) {
        String n = limpio(nombre);
        if (n.isEmpty()) return err("Escribe el nombre del autor.");
        if (n.length() > 150) return err("El nombre es demasiado largo (máximo 150 caracteres).");
        if (n.equalsIgnoreCase(ANONIMO)) return err("«" + ANONIMO + "» es un registro del sistema para obras sin autor.");
        Autor repetido = autores.findFirstByNombreIgnoreCase(n).orElse(null);
        if (repetido != null && !repetido.getId().equals(id)) return err("Ya existe un autor con ese nombre.");

        if (id == null) {
            Autor nuevo = new Autor();
            nuevo.setNombre(n);
            autores.save(nuevo);
            return ok("El autor «" + n + "» quedó registrado.");
        }
        Autor a = autores.findById(id).orElse(null);
        if (a == null) return err("No se encontró el autor.");
        if (a.isEsAnonimo()) return err("«" + ANONIMO + "» es un registro del sistema y no se puede editar.");
        a.setNombre(n);
        return ok("El autor se actualizó correctamente.");
    }

    @Transactional
    public Resultado eliminarAutor(Long id) {
        Autor a = id == null ? null : autores.findById(id).orElse(null);
        if (a == null) return err("No se encontró el autor.");
        if (a.isEsAnonimo()) return err("«" + ANONIMO + "» es un registro del sistema y no se puede eliminar.");
        long n = libros.countByAutoresId(a.getId());
        if (n > 0) return err("«" + a.getNombre() + "» tiene " + n + (n == 1 ? " libro asociado" : " libros asociados") + "; no se puede eliminar.");
        String nombre = a.getNombre();
        autores.delete(a);
        return ok("El autor «" + nombre + "» se eliminó.");
    }

    // ============================================================== UBICACIONES
    public List<AdminCatalogoDto.Ubicacion> ubicaciones() {
        Map<Long, Integer> copiasEn = new HashMap<>();
        for (Ejemplar e : ejemplares.findConTodoByOrderByFechaIngresoDesc()) {
            copiasEn.merge(e.getUbicacion().getId(), 1, Integer::sum);
        }
        return ubicaciones.findAll().stream()
                .sorted(Comparator.comparing(Ubicacion::getEstanteria).thenComparing(Ubicacion::getSeccion))
                .map(u -> new AdminCatalogoDto.Ubicacion(u.getId(), u.getEstanteria(), u.getSeccion(), copiasEn.getOrDefault(u.getId(), 0)))
                .toList();
    }

    public List<String> secciones() {
        return ubicaciones.findAll().stream().map(Ubicacion::getSeccion).distinct().sorted().toList();
    }

    @Transactional
    public Resultado guardarUbicacion(Long id, String estanteria, String seccion) {
        String e = limpio(estanteria).toUpperCase(ES);
        String s = limpio(seccion);
        if (e.isEmpty() || s.isEmpty()) return err("Indica la estantería y la sección.");
        if (e.length() > 30 || s.length() > 60) return err("La estantería admite hasta 30 caracteres y la sección hasta 60.");
        boolean repetida = ubicaciones.findAll().stream().anyMatch(u -> u.getEstanteria().equalsIgnoreCase(e)
                && u.getSeccion().equalsIgnoreCase(s) && !u.getId().equals(id));
        if (repetida) return err("Esa estantería ya existe en esa sección.");

        if (id == null) {
            Ubicacion nueva = new Ubicacion();
            nueva.setEstanteria(e);
            nueva.setSeccion(s);
            ubicaciones.save(nueva);
            return ok("La ubicación " + e + " · " + s + " quedó registrada.");
        }
        Ubicacion u = ubicaciones.findById(id).orElse(null);
        if (u == null) return err("No se encontró la ubicación.");
        u.setEstanteria(e);
        u.setSeccion(s);
        return ok("La ubicación se actualizó correctamente.");
    }

    @Transactional
    public Resultado eliminarUbicacion(Long id) {
        Ubicacion u = id == null ? null : ubicaciones.findById(id).orElse(null);
        if (u == null) return err("No se encontró la ubicación.");
        long n = ejemplares.countByUbicacionId(u.getId());
        if (n > 0) return err("En " + u.getEstanteria() + " · " + u.getSeccion() + " hay " + n + (n == 1 ? " ejemplar" : " ejemplares") + "; no se puede eliminar.");
        ubicaciones.delete(u);
        return ok("La ubicación se eliminó.");
    }

    // ------------------------------------------------------------------ helpers
    /** stock: por libro, [0] = copias que se pueden ofrecer ahora, [1] = copias totales sin las dañadas. */
    private AdminCatalogoDto.Libro aDto(Libro l, Map<Long, int[]> stock, int prestados) {
        int[] s = stock.getOrDefault(l.getId(), new int[] { 0, 0 });
        List<Long> autorIds = new ArrayList<>(l.getAutores().stream().map(Autor::getId).sorted().toList());
        return new AdminCatalogoDto.Libro(l.getId(), l.getIsbn(), l.getTitulo(),
                l.getEditorial() == null ? null : l.getEditorial().getId(), nombreEditorial(l),
                CatalogoService.autores(l.getAutores()), autorIds, l.getPaginas(), l.getFormato() == Libro.Formato.FISICO,
                l.getFormato().name(), l.getPortadaUrl(), l.getArchivoUrl(), s[0], s[1], (int) (l.getId() % TONOS) + 1,
                l.getCategoria(), l.getAnioPublicacion(), prestados);
    }

    private static String nombreEditorial(Libro l) {
        return l.getEditorial() == null ? "" : l.getEditorial().getNombre();
    }

    private static String normalTitulo(String titulo) {
        return CatalogoService.normalizar(titulo).replaceAll("\\s+", " ");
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
