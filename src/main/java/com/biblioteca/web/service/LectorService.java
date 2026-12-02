package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.HistorialLecturaDto;
import com.biblioteca.web.dto.HistorialPrestamoDto;
import com.biblioteca.web.dto.HistorialReservaDto;
import com.biblioteca.web.dto.LectorDto;
import com.biblioteca.web.dto.LibroDigitalDto;
import com.biblioteca.web.dto.LibroDto;
import com.biblioteca.web.dto.MultaLectorDto;
import com.biblioteca.web.dto.PrestamoLectorDto;
import com.biblioteca.web.dto.ReservaLectorDto;
import com.biblioteca.web.entity.HistorialLectura;
import com.biblioteca.web.entity.Libro;
import com.biblioteca.web.entity.Multa;
import com.biblioteca.web.entity.Prestamo;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.entity.Rol;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.HistorialLecturaRepository;
import com.biblioteca.web.repository.LibroRepository;
import com.biblioteca.web.repository.MultaRepository;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.ReservaRepository;
import com.biblioteca.web.repository.UsuarioRepository;
import com.biblioteca.web.security.UsuarioActual;

/**
 * Datos del lector que inició sesión, leídos de la base de datos.
 * "Quién es" sale siempre de usuarioActual.id(): ningún método recibe el id del usuario desde la pantalla,
 * así un lector nunca puede ver ni cambiar los datos de otro.
 *
 * Cada método público abre su propia transacción (por defecto de solo lectura) y devuelve DTOs ya armados,
 * porque con spring.jpa.open-in-view=false las entidades no se pueden usar desde las vistas.
 */
@Service
@Transactional(readOnly = true)
public class LectorService {

    public static final int MAX_PRESTAMOS = 3;                              // regla: máx. 3 libros físicos
    private static final int DIAS_AVISO = 5;                                // "Próximo" = vence en 5 días o menos
    private static final BigDecimal MULTA_POR_DIA = new BigDecimal("4");    // regla: S/ 4 por día
    private static final int MAX_HISTORIAL = 10;                            // filas de "historial" en cada pantalla
    private static final int MAX_LECTURAS = 30;
    private static final Locale ES = Locale.forLanguageTag("es-PE");

    private static final List<Prestamo.Estado> PRESTAMO_ABIERTO = List.of(Prestamo.Estado.ACTIVO, Prestamo.Estado.VENCIDO);
    private static final List<Reserva.Estado> RESERVA_EN_CURSO = List.of(Reserva.Estado.EN_COLA, Reserva.Estado.DISPONIBLE);
    private static final List<Reserva.Estado> RESERVA_CERRADA = List.of(Reserva.Estado.COMPLETADA, Reserva.Estado.CANCELADA);

    private final UsuarioActual usuarioActual;
    private final UsuarioRepository usuarios;
    private final PrestamoRepository prestamos;
    private final ReservaRepository reservas;
    private final MultaRepository multas;
    private final LibroRepository libros;
    private final HistorialLecturaRepository lecturas;
    private final CatalogoService catalogo;
    private final FilaReservasService fila;

    public LectorService(UsuarioActual usuarioActual, UsuarioRepository usuarios, PrestamoRepository prestamos,
                         ReservaRepository reservas, MultaRepository multas, LibroRepository libros,
                         HistorialLecturaRepository lecturas, CatalogoService catalogo, FilaReservasService fila) {
        this.usuarioActual = usuarioActual;
        this.usuarios = usuarios;
        this.prestamos = prestamos;
        this.reservas = reservas;
        this.multas = multas;
        this.libros = libros;
        this.lecturas = lecturas;
        this.catalogo = catalogo;
        this.fila = fila;
    }

    // ---------------------------------------------------------------- lector
    /** Los datos del carné: SELECT ... FROM usuario WHERE id = (usuario de la sesión). */
    public LectorDto obtenerLector() {
        Usuario u = usuario();
        String numero = u.getCodigoQr() != null ? u.getCodigoQr() : numeroLector(u.getFechaRegistro(), u.getId());

        return new LectorDto(
                u.getNombres() + " " + u.getApellidos(),
                primeraPalabra(u.getNombres()),
                inicial(u.getNombres()) + inicial(u.getApellidos()),
                numero,
                miembroDesde(u.getFechaRegistro()),
                u.getEstado().name(),
                numero,                                   // lo que lleva el QR del carné
                rolesTexto(u));
    }

    public static String numeroLector(LocalDateTime fechaRegistro, long id) {
        return String.format("BN-%d-%05d", fechaRegistro.getYear(), id);
    }

    public static String miembroDesde(LocalDateTime fechaRegistro) {
        return fechaRegistro.format(DateTimeFormatter.ofPattern("MMMM yyyy", ES));
    }

    private Usuario usuario() {
        return usuarios.findById(usuarioActual.id())
                .orElseThrow(() -> new IllegalStateException("El usuario de la sesión ya no existe"));
    }

    /** Roles para el menú, siempre en el mismo orden: Lector, Recepcionista, Admin. */
    private static List<String> rolesTexto(Usuario u) {
        Set<Rol.Nombre> suyos = u.getRoles().stream().map(Rol::getNombre).collect(Collectors.toSet());
        List<String> lista = new ArrayList<>();
        if (suyos.contains(Rol.Nombre.LECTOR)) {
            lista.add("Lector");
        }
        if (suyos.contains(Rol.Nombre.RECEPCIONISTA)) {
            lista.add("Recepcionista");
        }
        if (suyos.contains(Rol.Nombre.ADMIN)) {
            lista.add("Admin");
        }
        return lista;
    }

    private static String primeraPalabra(String texto) {
        return texto.trim().split("\\s+")[0];
    }

    private static String inicial(String texto) {
        String t = texto.trim();
        return t.isEmpty() ? "" : t.substring(0, 1).toUpperCase(ES);
    }

    // ------------------------------------------------------------- préstamos
    /** Préstamos abiertos del lector (prestamo.estado ACTIVO o VENCIDO), primero el que vence antes. */
    public List<PrestamoLectorDto> prestamosActivos() {
        return prestamos.findConLibroByUsuarioIdAndEstadoIn(usuarioActual.id(), PRESTAMO_ABIERTO).stream()
                .sorted(Comparator.comparing(Prestamo::getFechaLimite))
                .map(this::aPrestamoDto)
                .toList();
    }

    /**
     * El estado que ve el lector se calcula con la fecha de hoy: si ya pasó la fecha límite es VENCIDO,
     * aunque la fila todavía diga ACTIVO (la tarea programada del Paso 6 la actualizará).
     */
    private PrestamoLectorDto aPrestamoDto(Prestamo p) {
        Libro libro = p.getEjemplar().getLibro();
        long dias = ChronoUnit.DAYS.between(LocalDate.now(), p.getFechaLimite());
        String estado = dias < 0 ? "VENCIDO" : (dias <= DIAS_AVISO ? "PROXIMO" : "EN_PLAZO");
        BigDecimal multa = dias < 0 ? MULTA_POR_DIA.multiply(BigDecimal.valueOf(-dias)) : BigDecimal.ZERO;
        return new PrestamoLectorDto(p.getId(), libro.getTitulo(), CatalogoService.autores(libro.getAutores()),
                CatalogoService.tono(libro.getId()), formatoFecha(p.getFechaPrestamo()),
                formatoFecha(p.getFechaLimite()), dias, estado, multa, libro.getPortadaUrl());
    }

    /** La devolución más cercana (o la más atrasada). Null si no hay préstamos. */
    public PrestamoLectorDto proximaDevolucion(List<PrestamoLectorDto> prestamos) {
        return prestamos.stream()
                .min(Comparator.comparingLong(PrestamoLectorDto::diasRestantes))
                .orElse(null);
    }

    /** Los últimos 10 préstamos devueltos, con su multa si hubo retraso (tabla multa). */
    public List<HistorialPrestamoDto> historialPrestamos() {
        Long id = usuarioActual.id();
        Map<Long, Multa> multaPorPrestamo = multas.findConLibroByPrestamoUsuarioId(id).stream()
                .collect(Collectors.toMap(m -> m.getPrestamo().getId(), m -> m));

        return prestamos.findConLibroByUsuarioIdAndEstadoIn(id, List.of(Prestamo.Estado.DEVUELTO)).stream()
                .sorted(Comparator.comparing(Prestamo::getDevueltoEn, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(MAX_HISTORIAL)
                .map(p -> {
                    Libro libro = p.getEjemplar().getLibro();
                    Multa m = multaPorPrestamo.get(p.getId());
                    return new HistorialPrestamoDto(p.getId(), libro.getTitulo(),
                            CatalogoService.autores(libro.getAutores()), formatoFecha(p.getFechaDevolucion()),
                            m == null ? 0 : m.getDiasRetraso(),
                            m == null ? BigDecimal.ZERO : m.getMonto(),
                            m == null ? null : m.getEstado().name());
                })
                .toList();
    }

    /** SELECT COUNT(*) FROM prestamo WHERE usuario_id = ? AND estado = 'DEVUELTO' */
    public int librosLeidos() {
        return (int) prestamos.countByUsuarioIdAndEstado(usuarioActual.id(), Prestamo.Estado.DEVUELTO);
    }

    // -------------------------------------------------------------- reservas
    /** Reservas en curso (EN_COLA o DISPONIBLE): primero las que ya puede recoger, luego por antigüedad. */
    public List<ReservaLectorDto> reservas() {
        return reservas.findConLibroByUsuarioIdAndEstadoIn(usuarioActual.id(), RESERVA_EN_CURSO).stream()
                .sorted(Comparator.comparing((Reserva r) -> r.getEstado() != Reserva.Estado.DISPONIBLE)
                        .thenComparing(Reserva::getFechaReserva))
                .map(r -> new ReservaLectorDto(r.getId(), r.getLibro().getTitulo(),
                        CatalogoService.autores(r.getLibro().getAutores()), CatalogoService.tono(r.getLibro().getId()),
                        formatoFecha(r.getFechaReserva().toLocalDate()), r.getEstado().name(), r.getPosicion(),
                        r.getFechaVence() == null ? null : r.getFechaVence().truncatedTo(ChronoUnit.SECONDS).toString(),
                        r.getLibro().getPortadaUrl()))
                .toList();
    }

    /** Las últimas 10 reservas cerradas (COMPLETADA o CANCELADA). */
    public List<HistorialReservaDto> historialReservas() {
        return reservas.findConLibroByUsuarioIdAndEstadoIn(usuarioActual.id(), RESERVA_CERRADA).stream()
                .sorted(Comparator.comparing(Reserva::getFechaReserva).reversed())
                .limit(MAX_HISTORIAL)
                .map(r -> new HistorialReservaDto(r.getId(), r.getLibro().getTitulo(),
                        CatalogoService.autores(r.getLibro().getAutores()),
                        formatoFecha(r.getFechaReserva().toLocalDate()), r.getEstado().name()))
                .toList();
    }

    /**
     * Cancela una reserva del lector: reserva.estado = 'CANCELADA'. Los que estaban detrás suben un puesto
     * y, si la reserva ya tenía una copia apartada, esa copia pasa al siguiente de la fila.
     * Solo cancela reservas del usuario de la sesión y que sigan en curso; con cualquier otra no hace nada.
     */
    @Transactional
    public void cancelarReserva(Long id) {
        Reserva r = reservas.findByIdAndUsuarioId(id, usuarioActual.id()).orElse(null);
        if (r == null || !RESERVA_EN_CURSO.contains(r.getEstado())) {
            return;
        }
        Long libroId = r.getLibro().getId();
        libros.bloquearPorId(libroId);                    // nadie más toca la fila de este libro mientras tanto

        r.setEstado(Reserva.Estado.CANCELADA);
        r.setFechaVence(null);
        reservas.flush();                                 // que las consultas siguientes ya la vean cancelada

        // Reacomoda la fila: los que esperan quedan en los puestos 1, 2, 3...
        List<Reserva> enCola = reservas.findByLibroIdAndEstadoOrderByPosicionAsc(libroId, Reserva.Estado.EN_COLA);
        for (int i = 0; i < enCola.size(); i++) {
            enCola.get(i).setPosicion(i + 1);
        }
        fila.avanzar(libroId);                            // si quedó una copia libre, le toca al primero
    }

    // ------------------------------------------------------- historial de lectura
    /**
     * Libros que el lector consultó, agrupados por libro, el más reciente primero.
     * formato: TODOS, FISICO o EN_LINEA.
     */
    public List<HistorialLecturaDto> historialLectura(String formato) {
        // LinkedHashMap conserva el orden: la primera vez que aparece un libro es su consulta más reciente
        Map<Long, HistorialLectura> ultima = new LinkedHashMap<>();
        Map<Long, Integer> veces = new LinkedHashMap<>();
        for (HistorialLectura h : lecturas.findConLibroByUsuarioIdOrderByFechaConsultaDesc(usuarioActual.id())) {
            Long libroId = h.getLibro().getId();
            ultima.putIfAbsent(libroId, h);
            veces.merge(libroId, 1, Integer::sum);
        }

        boolean filtrar = "FISICO".equals(formato) || "EN_LINEA".equals(formato);
        return ultima.values().stream()
                .filter(h -> !filtrar || h.getLibro().getFormato().name().equals(formato))
                .limit(MAX_LECTURAS)
                .map(h -> new HistorialLecturaDto(h.getLibro().getId(), h.getLibro().getTitulo(),
                        CatalogoService.autores(h.getLibro().getAutores()), CatalogoService.tono(h.getLibro().getId()),
                        h.getLibro().getFormato().name(), formatoFechaHora(h.getFechaConsulta()),
                        veces.get(h.getLibro().getId()), h.getLibro().getPortadaUrl()))
                .toList();
    }

    public int totalConsultas(List<HistorialLecturaDto> lecturas) {
        return lecturas.stream().mapToInt(HistorialLecturaDto::veces).sum();
    }

    /** DELETE FROM historial_lectura WHERE usuario_id = ? */
    @Transactional
    public void borrarHistorialLectura() {
        lecturas.borrarDeUsuario(usuarioActual.id());
    }

    // ----------------------------------------------------------------- multas
    /**
     * Multas del lector =
     *  (1) EN_CURSO: préstamos vencidos sin devolver; se calculan con la fecha de hoy y suben S/ 4 por día;
     *  (2) PENDIENTE o PAGADA: filas de la tabla multa.
     * Si un préstamo ya tiene su fila en multa, no se repite como EN_CURSO.
     */
    public List<MultaLectorDto> multas() {
        Long id = usuarioActual.id();
        List<Multa> filas = multas.findConLibroByPrestamoUsuarioId(id);
        Set<Long> prestamosConMulta = filas.stream().map(m -> m.getPrestamo().getId()).collect(Collectors.toSet());

        List<MultaLectorDto> resultado = new ArrayList<>();
        for (Prestamo p : prestamos.findConLibroByUsuarioIdAndEstadoIn(id, PRESTAMO_ABIERTO)) {
            long retraso = ChronoUnit.DAYS.between(p.getFechaLimite(), LocalDate.now());
            if (retraso > 0 && !prestamosConMulta.contains(p.getId())) {
                Libro libro = p.getEjemplar().getLibro();
                resultado.add(new MultaLectorDto(p.getId(), libro.getTitulo(),
                        CatalogoService.autores(libro.getAutores()), formatoFecha(p.getFechaLimite()),
                        (int) retraso, MULTA_POR_DIA.multiply(BigDecimal.valueOf(retraso)), "EN_CURSO", null));
            }
        }

        filas.stream()
                .sorted(Comparator.comparing((Multa m) -> m.getEstado() == Multa.Estado.PAGADA)      // pendientes primero
                        .thenComparing(m -> m.getPrestamo().getFechaLimite(), Comparator.reverseOrder()))
                .forEach(m -> {
                    Libro libro = m.getPrestamo().getEjemplar().getLibro();
                    resultado.add(new MultaLectorDto(m.getId(), libro.getTitulo(),
                            CatalogoService.autores(libro.getAutores()),
                            formatoFecha(m.getPrestamo().getFechaLimite()), m.getDiasRetraso(), m.getMonto(),
                            m.getEstado().name(),
                            m.getCobradoEn() == null ? null : formatoFecha(m.getCobradoEn().toLocalDate())));
                });
        return resultado;
    }

    /** Lo que debe hoy: multas EN_CURSO + PENDIENTE. */
    public BigDecimal totalPendiente(List<MultaLectorDto> multas) {
        return multas.stream().filter(m -> !"PAGADA".equals(m.estado()))
                .map(MultaLectorDto::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Lo que ya pagó (multas con estado PAGADA). */
    public BigDecimal totalPagado(List<MultaLectorDto> multas) {
        return multas.stream().filter(m -> "PAGADA".equals(m.estado()))
                .map(MultaLectorDto::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Lo que debe hoy, para la vista general: es el mismo total de "Mis multas"
     * (préstamos vencidos sin devolver + multas PENDIENTE de libros ya devueltos).
     */
    public BigDecimal multasPendientes(List<PrestamoLectorDto> prestamos) {
        return totalPendiente(multas());
    }

    // ---------------------------------------------------------------- catálogo
    /** Las categorías de los libros físicos, con "Todos" al inicio. */
    public List<String> categoriasCatalogo() {
        return catalogo.categoriasFisicos();
    }

    /** Libros físicos: búsqueda por título, autor, categoría o editorial (sin distinguir mayúsculas ni tildes). */
    public List<LibroDto> catalogo(String q, String categoria) {
        return catalogo.buscarFisicos(q, categoria);
    }

    /** Ejemplares totales por libro (sin los dañados), para "3 de 8 ejemplares". */
    public Map<Long, Integer> totalesEjemplares() {
        return catalogo.totalesEjemplares();
    }

    // ------------------------------------------------------- biblioteca digital
    /** Las categorías de los libros en línea, con "Todos" al inicio (son los filtros de esa pantalla). */
    public List<String> categoriasDigital() {
        return catalogo.categoriasDigitales();
    }

    /** Misma búsqueda del catálogo, pero solo libros EN_LINEA. */
    public List<LibroDigitalDto> bibliotecaDigital(String q, String categoria) {
        return catalogo.buscarDigitales(q, categoria);
    }

    public LibroDigitalDto libroDigital(Long id) {
        return catalogo.digital(id);
    }

    /** Los 3 libros en línea que el lector abrió más recientemente ("Seguir leyendo"). */
    public List<HistorialLecturaDto> seguirLeyendo() {
        return historialLectura("EN_LINEA").stream().limit(3).toList();
    }

    /** Se llama al abrir un libro en línea: INSERT INTO historial_lectura (usuario_id, libro_id). */
    @Transactional
    public void registrarConsulta(Long libroId) {
        if (!libros.existsById(libroId)) {
            return;
        }
        HistorialLectura h = new HistorialLectura();
        h.setUsuario(usuarios.getReferenceById(usuarioActual.id()));
        h.setLibro(libros.getReferenceById(libroId));
        lecturas.save(h);                                 // fecha_consulta se completa sola (@PrePersist)
    }

    // ------------------------------------------------------------ reservar libro
    /** Resultado de intentar reservar: ok + el mensaje que se le muestra al lector. */
    public record ResultadoReserva(boolean ok, String mensaje) {
    }

    /**
     * Reserva un libro para el lector, respetando las reglas:
     *  - la cuenta debe estar ACTIVA;
     *  - solo se reservan libros físicos;
     *  - no puede haber dos reservas en curso del mismo título (además lo impide el índice uq_reserva_en_curso);
     *  - no se reserva un título que ya tiene prestado (regla "sin duplicidad");
     *  - si hay una copia libre, la reserva nace DISPONIBLE con fecha_vence = ahora + 24 h;
     *  - si no hay, entra EN_COLA en el último puesto de la fila de ese libro.
     */
    @Transactional
    public ResultadoReserva reservarLibro(Long libroId) {
        Usuario u = usuario();
        if (u.getEstado() != Usuario.Estado.ACTIVO) {
            return new ResultadoReserva(false, "Tu cuenta está bloqueada, por ahora no puedes reservar libros.");
        }
        Libro libro = libros.bloquearPorId(libroId).orElse(null);       // toma el libro: la fila no cambia mientras tanto
        if (libro == null) {
            return new ResultadoReserva(false, "No encontramos ese libro.");
        }
        if (libro.getFormato() != Libro.Formato.FISICO) {
            return new ResultadoReserva(false, "«" + libro.getTitulo() + "» es un libro en línea: puedes leerlo cuando quieras en la Biblioteca digital.");
        }
        if (reservas.existsByUsuarioIdAndLibroIdAndEstadoIn(u.getId(), libroId, RESERVA_EN_CURSO)) {
            return new ResultadoReserva(false, "Ya tienes una reserva en curso de «" + libro.getTitulo() + "».");
        }
        if (prestamos.existsByUsuarioIdAndEjemplarLibroIdAndEstadoIn(u.getId(), libroId, PRESTAMO_ABIERTO)) {
            return new ResultadoReserva(false, "Ya tienes prestado «" + libro.getTitulo() + "». Devuélvelo antes de reservarlo otra vez.");
        }

        int enCola = fila.enCola(libroId);
        boolean hayCopiaLibre = fila.libres(libroId) > 0 && enCola == 0;     // si hay gente esperando, se respeta la fila

        Reserva r = new Reserva();
        r.setUsuario(u);
        r.setLibro(libro);
        if (hayCopiaLibre) {
            r.setEstado(Reserva.Estado.DISPONIBLE);
            r.setPosicion(1);
            r.setFechaVence(FilaReservasService.venceDesdeAhora());
        } else {
            r.setEstado(Reserva.Estado.EN_COLA);
            r.setPosicion(enCola + 1);
        }
        // Si dos clics llegaran a la vez, el segundo espera al primero (el libro está tomado) y ve la reserva ya creada.
        // Como último seguro, el índice único uq_reserva_en_curso de la base impide el duplicado.
        reservas.save(r);

        if (hayCopiaLibre) {
            return new ResultadoReserva(true,
                    "Reservamos «" + libro.getTitulo() + "». Tienes 24 horas para recogerlo en ventanilla.");
        }
        return new ResultadoReserva(true, "Te pusimos en la fila de «" + libro.getTitulo() + "», puesto #"
                + r.getPosicion() + ". Te avisaremos cuando esté disponible.");
    }

    // --------------------------------------------------------------- favoritos
    /** Libros favoritos del lector, el más reciente primero (tabla favorito). */
    public List<LibroDto> favoritos() {
        return catalogo.porIds(libros.idsFavoritos(usuarioActual.id()));
    }

    /** SELECT libro_id FROM favorito WHERE usuario_id = ? (para pintar el corazón relleno en el catálogo) */
    public Set<Long> idsFavoritos() {
        return new HashSet<>(libros.idsFavoritos(usuarioActual.id()));
    }

    /** DELETE FROM favorito WHERE usuario_id = ? AND libro_id = ? */
    @Transactional
    public void quitarFavorito(Long libroId) {
        libros.quitarFavorito(usuarioActual.id(), libroId);
    }

    /**
     * Si ya es favorito lo quita; si no, lo agrega (INSERT INTO favorito (usuario_id, libro_id)).
     * Devuelve true si quedó como favorito.
     */
    @Transactional
    public boolean alternarFavorito(Long libroId) {
        Long id = usuarioActual.id();
        if (libros.quitarFavorito(id, libroId) > 0) {
            return false;
        }
        if (!libros.existsById(libroId)) {
            return false;                                  // el libro no existe: no hay nada que guardar
        }
        libros.agregarFavorito(id, libroId);
        return true;
    }

    public int totalFavoritos() {
        return libros.idsFavoritos(usuarioActual.id()).size();
    }

    // ------------------------------------------------------------------ avisos
    /** Avisos de la campana: estado de la cuenta, devoluciones cercanas o vencidas y reservas. */
    public List<String> avisos(List<PrestamoLectorDto> prestamos, List<ReservaLectorDto> reservas) {
        List<String> avisos = new ArrayList<>();

        Usuario.Estado estado = usuario().getEstado();
        if (estado == Usuario.Estado.BLOQUEADO) {
            avisos.add("Tu cuenta está bloqueada. Devuelve los libros vencidos y paga tus multas en ventanilla para reactivarla.");
        } else if (estado == Usuario.Estado.BLOQUEADO_PERMANENTE) {
            avisos.add("Tu cuenta tiene un bloqueo permanente. Acércate a la biblioteca para revisar tu caso.");
        }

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
        return fecha == null ? "" : fecha.format(DateTimeFormatter.ofPattern("d MMM yyyy", ES)).replace(".", "");
    }

    private String formatoFechaHora(LocalDateTime fecha) {
        return fecha.format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", ES)).replace(".", "");
    }
}
