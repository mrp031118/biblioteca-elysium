package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.HistorialLecturaDto;
import com.biblioteca.web.dto.HistorialPrestamoDto;
import com.biblioteca.web.dto.HistorialReservaDto;
import com.biblioteca.web.dto.LectorDto;
import com.biblioteca.web.dto.LibroDigitalDto;
import com.biblioteca.web.dto.LibroDto;
import com.biblioteca.web.dto.MultaLectorDto;
import com.biblioteca.web.dto.PrestamoLectorDto;
import com.biblioteca.web.dto.ReservaLectorDto;

/**
 * Datos del lector.
 * POR AHORA SON DATOS DE PRUEBA: más adelante cada método se reemplaza
 * por consultas a la base de datos (usuario, prestamo, reserva, multa, favorito).
 */
@Service
public class LectorService {

    public static final int MAX_PRESTAMOS = 3;                      // regla: máx. 3 libros físicos
    private static final int DIAS_AVISO = 5;                        // "Próximo" = vence en 5 días o menos
    private static final BigDecimal MULTA_POR_DIA = new BigDecimal("4");   // regla: S/ 4 por día
    private static final Locale ES = Locale.forLanguageTag("es-PE");

    /** Solo para la demo: reservas en curso en memoria (luego serán filas de la tabla reserva). */
    private final List<ReservaLectorDto> reservasActivas = new CopyOnWriteArrayList<>(List.of(
            new ReservaLectorDto(1L, "La ciudad y los perros", "Mario Vargas Llosa", "ocre",
                    formatoFecha(LocalDate.now().minusDays(4)), "EN_COLA", 2, null)));
    private final AtomicLong siguienteIdReserva = new AtomicLong(100);

    /** Solo para la demo: ids de los libros favoritos, el más reciente primero (luego será la tabla favorito). */
    private final List<Long> favoritosIds = new CopyOnWriteArrayList<>(List.of(2L, 1L));

    /** Solo para la demo: historial de lectura en memoria, el más reciente primero (luego será la tabla historial_lectura). */
    private final List<HistorialLecturaDto> lecturas = new CopyOnWriteArrayList<>(List.of(
            new HistorialLecturaDto(5L, "El Aleph", "Jorge Luis Borges", "pizarra", "EN_LINEA",
                    formatoFechaHora(LocalDateTime.now().minusHours(20)), 3),
            new HistorialLecturaDto(1L, "Cien años de soledad", "Gabriel García Márquez", "teal", "FISICO",
                    formatoFechaHora(LocalDateTime.now().minusDays(2)), 2),
            new HistorialLecturaDto(6L, "Los ríos profundos", "José María Arguedas", "verde", "EN_LINEA",
                    formatoFechaHora(LocalDateTime.now().minusDays(6)), 1),
            new HistorialLecturaDto(7L, "Pedro Páramo", "Juan Rulfo", "ocre", "FISICO",
                    formatoFechaHora(LocalDateTime.now().minusDays(20)), 1)));

    // ---------------------------------------------------------------- lector
    public LectorDto obtenerLector() {
        LocalDateTime fechaRegistro = LocalDateTime.of(2022, 3, 14, 10, 0);   // usuario.fecha_registro
        long id = 8471;                                                       // usuario.id

        return new LectorDto(
                "María González",
                "María",
                "MG",
                numeroLector(fechaRegistro, id),
                miembroDesde(fechaRegistro),
                "ACTIVO",                         // usuario.estado
                numeroLector(fechaRegistro, id),  // usuario.codigo_qr
                List.of("Lector"));               // usuario_rol
    }

    public static String numeroLector(LocalDateTime fechaRegistro, long id) {
        return String.format("BN-%d-%05d", fechaRegistro.getYear(), id);
    }

    public static String miembroDesde(LocalDateTime fechaRegistro) {
        return fechaRegistro.format(DateTimeFormatter.ofPattern("MMMM yyyy", ES));
    }

    // ------------------------------------------------------------- préstamos
    /** SELECT ... FROM prestamo WHERE usuario_id = ? AND estado IN ('ACTIVO','VENCIDO') ORDER BY fecha_limite */
    public List<PrestamoLectorDto> prestamosActivos() {
        LocalDate hoy = LocalDate.now();
        return List.of(
                prestamo(1L, "Cien años de soledad", "Gabriel García Márquez", "teal", hoy.minusDays(9), hoy.plusDays(5)),
                prestamo(2L, "Rayuela", "Julio Cortázar", "arena", hoy.minusDays(3), hoy.plusDays(18)));
    }

    private PrestamoLectorDto prestamo(Long id, String titulo, String autor, String portada,
                                       LocalDate prestado, LocalDate limite) {
        long dias = ChronoUnit.DAYS.between(LocalDate.now(), limite);
        String estado = dias < 0 ? "VENCIDO" : (dias <= DIAS_AVISO ? "PROXIMO" : "EN_PLAZO");
        BigDecimal multa = dias < 0 ? MULTA_POR_DIA.multiply(BigDecimal.valueOf(-dias)) : BigDecimal.ZERO;
        return new PrestamoLectorDto(id, titulo, autor, portada,
                formatoFecha(prestado), formatoFecha(limite), dias, estado, multa);
    }

    /** La devolución más cercana (o la más atrasada). Null si no hay préstamos. */
    public PrestamoLectorDto proximaDevolucion(List<PrestamoLectorDto> prestamos) {
        return prestamos.stream()
                .min(Comparator.comparingLong(PrestamoLectorDto::diasRestantes))
                .orElse(null);
    }

    /** SELECT ... FROM prestamo WHERE usuario_id = ? AND estado = 'DEVUELTO' ORDER BY fecha_devolucion DESC LIMIT 10 */
    public List<HistorialPrestamoDto> historialPrestamos() {
        LocalDate hoy = LocalDate.now();
        return List.of(
                devuelto(10L, "El laberinto de la soledad", "Octavio Paz", hoy.minusDays(45), hoy.minusDays(45), null),
                devuelto(11L, "La casa de los espíritus", "Isabel Allende", hoy.minusDays(60), hoy.minusDays(58), "PAGADA"),
                devuelto(12L, "Historia de América Latina", "Tulio Halperín Donghi", hoy.minusDays(70), hoy.minusDays(72), null));
    }

    private HistorialPrestamoDto devuelto(Long id, String titulo, String autor,
                                          LocalDate limite, LocalDate devolucion, String estadoMulta) {
        int retraso = (int) Math.max(0, ChronoUnit.DAYS.between(limite, devolucion));
        BigDecimal multa = MULTA_POR_DIA.multiply(BigDecimal.valueOf(retraso));
        return new HistorialPrestamoDto(id, titulo, autor, formatoFecha(devolucion), retraso, multa,
                retraso > 0 ? estadoMulta : null);
    }

    /** SELECT COUNT(*) FROM prestamo WHERE usuario_id = ? AND estado = 'DEVUELTO' */
    public int librosLeidos() {
        return 18;
    }

    // -------------------------------------------------------------- reservas
    /** SELECT ... FROM reserva WHERE usuario_id = ? AND estado IN ('EN_COLA','DISPONIBLE') ORDER BY fecha_reserva */
    public List<ReservaLectorDto> reservas() {
        return List.copyOf(reservasActivas);
    }

    /** SELECT ... FROM reserva WHERE usuario_id = ? AND estado IN ('COMPLETADA','CANCELADA') ORDER BY fecha_reserva DESC LIMIT 10 */
    public List<HistorialReservaDto> historialReservas() {
        LocalDate hoy = LocalDate.now();
        return List.of(
                new HistorialReservaDto(20L, "Cien años de soledad", "Gabriel García Márquez", formatoFecha(hoy.minusDays(30)), "COMPLETADA"),
                new HistorialReservaDto(21L, "Pedro Páramo", "Juan Rulfo", formatoFecha(hoy.minusDays(52)), "CANCELADA"));
    }

    /**
     * Cancela una reserva del lector: reserva.estado = 'CANCELADA' y baja una posición
     * a los que estaban detrás en la fila (reserva.posicion - 1). Si estaba DISPONIBLE,
     * el ejemplar pasa al siguiente de la fila. Verifica que la reserva sea de este usuario.
     */
    public void cancelarReserva(Long id) {
        reservasActivas.removeIf(r -> r.id().equals(id));
    }

    // ------------------------------------------------------- historial de lectura
    /**
     * Libros que el lector consultó, el más reciente primero. formato: TODOS, FISICO o EN_LINEA.
     * SELECT l.id, l.titulo, l.formato, MAX(h.fecha_consulta) AS ultima, COUNT(*) AS veces
     *   FROM historial_lectura h JOIN libro l ON l.id = h.libro_id
     *  WHERE h.usuario_id = ? [AND l.formato = ?]
     *  GROUP BY l.id ORDER BY ultima DESC LIMIT 30
     */
    public List<HistorialLecturaDto> historialLectura(String formato) {
        if ("FISICO".equals(formato) || "EN_LINEA".equals(formato)) {
            return lecturas.stream().filter(h -> h.formato().equals(formato)).toList();
        }
        return List.copyOf(lecturas);
    }

    public int totalConsultas(List<HistorialLecturaDto> lecturas) {
        return lecturas.stream().mapToInt(HistorialLecturaDto::veces).sum();
    }

    /** DELETE FROM historial_lectura WHERE usuario_id = ? */
    public void borrarHistorialLectura() {
        lecturas.clear();
    }

    private String formatoFechaHora(LocalDateTime fecha) {
        return fecha.format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", ES)).replace(".", "");
    }

    // ----------------------------------------------------------------- multas
    /**
     * Multas del lector = (1) préstamos vencidos sin devolver (EN_CURSO, se calculan al vuelo)
     * + (2) filas de la tabla multa de sus préstamos (PENDIENTE o PAGADA).
     * SELECT m.*, l.titulo ... FROM multa m JOIN prestamo p ON p.id = m.prestamo_id
     *   JOIN ejemplar e ON e.id = p.ejemplar_id JOIN libro l ON l.id = e.libro_id
     *  WHERE p.usuario_id = ? ORDER BY m.estado, p.fecha_limite DESC
     */
    public List<MultaLectorDto> multas() {
        List<MultaLectorDto> multas = new ArrayList<>();

        for (PrestamoLectorDto p : prestamosActivos()) {
            if ("VENCIDO".equals(p.estado())) {
                multas.add(new MultaLectorDto(p.id(), p.titulo(), p.autor(), p.fechaLimiteTexto(),
                        (int) -p.diasRestantes(), p.multa(), "EN_CURSO", null));
            }
        }

        LocalDate hoy = LocalDate.now();
        multas.add(new MultaLectorDto(30L, "Pedro Páramo", "Juan Rulfo", formatoFecha(hoy.minusDays(20)),
                2, MULTA_POR_DIA.multiply(BigDecimal.valueOf(2)), "PENDIENTE", null));
        multas.add(new MultaLectorDto(11L, "La casa de los espíritus", "Isabel Allende", formatoFecha(hoy.minusDays(60)),
                2, MULTA_POR_DIA.multiply(BigDecimal.valueOf(2)), "PAGADA", formatoFecha(hoy.minusDays(58))));
        return multas;
    }

    /** Lo que debe hoy: multas EN_CURSO + PENDIENTE. */
    public BigDecimal totalPendiente(List<MultaLectorDto> multas) {
        return multas.stream().filter(m -> !"PAGADA".equals(m.estado()))
                .map(MultaLectorDto::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Lo que ya pagó (SUM(monto) de multa con estado PAGADA). */
    public BigDecimal totalPagado(List<MultaLectorDto> multas) {
        return multas.stream().filter(m -> "PAGADA".equals(m.estado()))
                .map(MultaLectorDto::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // ------------------------------------------------------------- resúmenes
    // ---------------------------------------------------------------- catálogo
    /** SELECT ... FROM libro (con COUNT de ejemplares DISPONIBLE). Por ahora, 8 libros de prueba. */
    private List<LibroDto> catalogoCompleto() {
        return List.of(
                new LibroDto(1L, "Cien años de soledad", "Gabriel García Márquez", "Literatura", 1967, 3, "teal"),
                new LibroDto(3L, "La ciudad y los perros", "Mario Vargas Llosa", "Literatura", 1963, 0, "ocre"),
                new LibroDto(4L, "Historia de América Latina", "Tulio Halperín Donghi", "Historia", 1998, 6, "mostaza"),
                new LibroDto(10L, "El laberinto de la soledad", "Octavio Paz", "Ensayo", 1950, 2, "azul"),
                new LibroDto(2L, "Rayuela", "Julio Cortázar", "Literatura", 1963, 4, "arena"),
                new LibroDto(11L, "Las venas abiertas de América Latina", "Eduardo Galeano", "Historia", 1971, 1, "rojo"),
                new LibroDto(12L, "La casa de los espíritus", "Isabel Allende", "Literatura", 1982, 5, "verde"),
                new LibroDto(13L, "Pedagogía del oprimido", "Paulo Freire", "Educación", 1968, 0, "pizarra"));
    }

    public List<String> categoriasCatalogo() {
        return List.of("Todos", "Literatura", "Historia", "Ensayo", "Educación");
    }

    /**
     * Búsqueda por título, autor o categoría (sin distinguir mayúsculas ni tildes).
     * SELECT ... FROM libro l JOIN libro_autor ... WHERE (l.titulo ILIKE ? OR autor ILIKE ? OR categoría ILIKE ?)
     */
    public List<LibroDto> catalogo(String q, String categoria) {
        String texto = normalizar(q);
        return catalogoCompleto().stream()
                .filter(l -> categoria == null || "Todos".equals(categoria) || l.categoria().equals(categoria))
                .filter(l -> texto.isBlank()
                        || normalizar(l.titulo()).contains(texto)
                        || normalizar(l.autor()).contains(texto)
                        || normalizar(l.categoria()).contains(texto))
                .toList();
    }

    private static String normalizar(String texto) {
        String t = texto == null ? "" : texto;
        return Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(ES).trim();
    }

    // ------------------------------------------------------- biblioteca digital
    /** SELECT ... FROM libro WHERE formato = 'EN_LINEA'. Por ahora, 6 libros de prueba (sin archivo real). */
    private List<LibroDigitalDto> bibliotecaCompleta() {
        return List.of(
                new LibroDigitalDto(5L, "El Aleph", "Jorge Luis Borges", "Literatura", 1949, 180, "pizarra", null),
                new LibroDigitalDto(6L, "Los ríos profundos", "José María Arguedas", "Literatura", 1958, 232, "verde", null),
                new LibroDigitalDto(20L, "Tradiciones peruanas", "Ricardo Palma", "Literatura", 1872, 350, "ocre", null),
                new LibroDigitalDto(21L, "Siete ensayos de interpretación de la realidad peruana", "José Carlos Mariátegui", "Ensayo", 1928, 400, "azul", null),
                new LibroDigitalDto(22L, "Comentarios reales", "Inca Garcilaso de la Vega", "Historia", 1609, 480, "mostaza", null),
                new LibroDigitalDto(23L, "Emilio, o De la educación", "Jean-Jacques Rousseau", "Educación", 1762, 560, "rojo", null));
    }

    /** Misma búsqueda del catálogo (título, autor o categoría), pero solo libros EN_LINEA. */
    public List<LibroDigitalDto> bibliotecaDigital(String q, String categoria) {
        String texto = normalizar(q);
        return bibliotecaCompleta().stream()
                .filter(l -> categoria == null || "Todos".equals(categoria) || l.categoria().equals(categoria))
                .filter(l -> texto.isBlank()
                        || normalizar(l.titulo()).contains(texto)
                        || normalizar(l.autor()).contains(texto)
                        || normalizar(l.categoria()).contains(texto))
                .toList();
    }

    public LibroDigitalDto libroDigital(Long id) {
        return bibliotecaCompleta().stream().filter(l -> l.id().equals(id)).findFirst().orElse(null);
    }

    /** Los 3 libros en línea que el lector abrió más recientemente ("Seguir leyendo"). */
    public List<HistorialLecturaDto> seguirLeyendo() {
        return lecturas.stream().filter(h -> "EN_LINEA".equals(h.formato())).limit(3).toList();
    }

    /**
     * Se llama al abrir un libro en línea: INSERT INTO historial_lectura (usuario_id, libro_id).
     * Aquí se simula agrupando por libro (última fecha y número de veces).
     */
    public void registrarConsulta(Long libroId) {
        LibroDigitalDto libro = libroDigital(libroId);
        if (libro == null) {
            return;
        }
        int veces = 1;
        for (HistorialLecturaDto h : lecturas) {
            if (h.libroId().equals(libroId)) {
                veces = h.veces() + 1;
                lecturas.remove(h);
                break;
            }
        }
        lecturas.add(0, new HistorialLecturaDto(libro.id(), libro.titulo(), libro.autor(), libro.portada(),
                "EN_LINEA", formatoFechaHora(LocalDateTime.now()), veces));
    }

    // ------------------------------------------------------- detalle del libro
    /** Ejemplares totales por libro: SELECT libro_id, COUNT(*) FROM ejemplar WHERE estado <> 'DANADO' GROUP BY libro_id */
    public Map<Long, Integer> totalesEjemplares() {
        return Map.of(1L, 8, 3L, 4, 4L, 10, 10L, 5, 2L, 6, 11L, 3, 12L, 7, 13L, 2);
    }

    /** Resultado de intentar reservar: ok + el mensaje que se le muestra al lector. */
    public record ResultadoReserva(boolean ok, String mensaje) {
    }

    /**
     * Reserva un libro para el lector, respetando las reglas:
     *  - la cuenta debe estar ACTIVA;
     *  - no puede haber dos reservas en curso del mismo título (índice uq_reserva_en_curso);
     *  - si hay ejemplares disponibles, la reserva nace DISPONIBLE con fecha_vence = ahora + 24 h;
     *  - si no hay, entra EN_COLA con posicion = MAX(posicion) + 1 de ese libro.
     * (Por ahora se compara por título; en la base será por libro_id.)
     */
    public ResultadoReserva reservarLibro(Long libroId) {
        LibroDto libro = catalogoCompleto().stream().filter(l -> l.id().equals(libroId)).findFirst().orElse(null);
        if (libro == null) {
            return new ResultadoReserva(false, "No encontramos ese libro.");
        }
        if (!"ACTIVO".equals(obtenerLector().estado())) {
            return new ResultadoReserva(false, "Tu cuenta está bloqueada, por ahora no puedes reservar libros.");
        }
        if (reservasActivas.stream().anyMatch(r -> r.titulo().equals(libro.titulo()))) {
            return new ResultadoReserva(false, "Ya tienes una reserva en curso de «" + libro.titulo() + "».");
        }

        String hoy = formatoFecha(LocalDate.now());
        long id = siguienteIdReserva.getAndIncrement();
        if (libro.disponibles() > 0) {
            reservasActivas.add(new ReservaLectorDto(id, libro.titulo(), libro.autor(), libro.portada(), hoy,
                    "DISPONIBLE", 1, LocalDateTime.now().plusHours(24).toString()));
            return new ResultadoReserva(true,
                    "Reservamos «" + libro.titulo() + "». Tienes 24 horas para recogerlo en ventanilla.");
        }
        int posicion = 1 + (int) (libroId % 3);   // demo; en la base: MAX(posicion) + 1
        reservasActivas.add(new ReservaLectorDto(id, libro.titulo(), libro.autor(), libro.portada(), hoy,
                "EN_COLA", posicion, null));
        return new ResultadoReserva(true,
                "Te pusimos en la fila de «" + libro.titulo() + "», puesto #" + posicion + ". Te avisaremos cuando esté disponible.");
    }

    // --------------------------------------------------------------- favoritos
    /**
     * Libros favoritos del lector, el más reciente primero.
     * SELECT l.id, l.titulo, ..., COUNT(e.id) FILTER (WHERE e.estado = 'DISPONIBLE') AS disponibles
     *   FROM favorito f JOIN libro l ON l.id = f.libro_id
     *   LEFT JOIN ejemplar e ON e.libro_id = l.id
     *  WHERE f.usuario_id = ? GROUP BY l.id, f.fecha ORDER BY f.fecha DESC
     */
    public List<LibroDto> favoritos() {
        List<LibroDto> todos = catalogoCompleto();
        return favoritosIds.stream()
                .map(id -> todos.stream().filter(l -> l.id().equals(id)).findFirst().orElse(null))
                .filter(Objects::nonNull)
                .toList();
    }

    /** SELECT libro_id FROM favorito WHERE usuario_id = ? (para pintar el corazón relleno en el catálogo) */
    public Set<Long> idsFavoritos() {
        return Set.copyOf(favoritosIds);
    }

    /** DELETE FROM favorito WHERE usuario_id = ? AND libro_id = ? */
    public void quitarFavorito(Long libroId) {
        favoritosIds.remove(libroId);
    }

    /**
     * Si ya es favorito lo quita; si no, lo agrega (INSERT INTO favorito (usuario_id, libro_id)).
     * Devuelve true si quedó como favorito.
     */
    public boolean alternarFavorito(Long libroId) {
        if (favoritosIds.remove(libroId)) {
            return false;
        }
        favoritosIds.add(0, libroId);
        return true;
    }

    public int totalFavoritos() {
        return favoritos().size();
    }

    public BigDecimal multasPendientes(List<PrestamoLectorDto> prestamos) {
        return prestamos.stream().map(PrestamoLectorDto::multa).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public List<String> avisos(List<PrestamoLectorDto> prestamos, List<ReservaLectorDto> reservas) {
        List<String> avisos = new ArrayList<>();
        for (PrestamoLectorDto p : prestamos) {
            if ("VENCIDO".equals(p.estado())) {
                avisos.add("«" + p.titulo() + "» está vencido. Devuélvelo para evitar el bloqueo de tu cuenta.");
            } else if ("PROXIMO".equals(p.estado())) {
                avisos.add("Devuelve «" + p.titulo() + "» antes del " + p.fechaLimiteTexto() + ".");
            }
        }
        for (ReservaLectorDto r : reservas) {
            if ("DISPONIBLE".equals(r.estado())) {
                avisos.add("«" + r.titulo() + "» ya está disponible. Recógelo en ventanilla.");
            } else {
                avisos.add("Estás en el puesto #" + r.posicion() + " de la fila de «" + r.titulo() + "».");
            }
        }
        return avisos;
    }

    // ----------------------------------------------------------------- textos
    public String saludo() {
        int hora = LocalTime.now().getHour();
        return hora < 12 ? "Buenos días" : (hora < 19 ? "Buenas tardes" : "Buenas noches");
    }

    public String hoyTexto() {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", ES));
    }

    private String formatoFecha(LocalDate fecha) {
        return fecha.format(DateTimeFormatter.ofPattern("d MMM yyyy", ES)).replace(".", "");
    }
}