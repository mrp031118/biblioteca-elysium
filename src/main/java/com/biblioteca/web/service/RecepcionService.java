package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.AvisoVentanillaDto;
import com.biblioteca.web.dto.MovimientoDto;
import com.biblioteca.web.dto.RecepcionistaDto;
import com.biblioteca.web.dto.ResumenVentanillaDto;
import com.biblioteca.web.entity.AsignacionTurno;
import com.biblioteca.web.entity.Ejemplar;
import com.biblioteca.web.entity.Multa;
import com.biblioteca.web.entity.Prestamo;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.entity.Rol;
import com.biblioteca.web.entity.Turno;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.AsignacionTurnoRepository;
import com.biblioteca.web.repository.EjemplarRepository;
import com.biblioteca.web.repository.MultaRepository;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.ReservaRepository;
import com.biblioteca.web.repository.UsuarioRepository;
import com.biblioteca.web.security.UsuarioActual;

/**
 * Panel de la recepcionista, con datos reales: quién es y su turno de hoy,
 * los números del día, la actividad reciente de ventanilla y los avisos.
 */
@Service
@Transactional(readOnly = true)
public class RecepcionService {

    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final int DIAS_BLOQUEO = 3;                 // regla: bloqueo a los 3 días de retraso
    private static final int MAX_MOVIMIENTOS = 6;
    private static final List<Prestamo.Estado> ABIERTO = VentanillaApoyo.PRESTAMO_ABIERTO;

    private final UsuarioActual usuarioActual;
    private final UsuarioRepository usuarios;
    private final AsignacionTurnoRepository asignaciones;
    private final PrestamoRepository prestamos;
    private final ReservaRepository reservas;
    private final MultaRepository multas;
    private final EjemplarRepository ejemplares;

    public RecepcionService(UsuarioActual usuarioActual, UsuarioRepository usuarios,
                            AsignacionTurnoRepository asignaciones, PrestamoRepository prestamos,
                            ReservaRepository reservas, MultaRepository multas, EjemplarRepository ejemplares) {
        this.usuarioActual = usuarioActual;
        this.usuarios = usuarios;
        this.asignaciones = asignaciones;
        this.prestamos = prestamos;
        this.reservas = reservas;
        this.multas = multas;
        this.ejemplares = ejemplares;
    }

    // ------------------------------------------------------- recepcionista
    /** La recepcionista de la sesión y su turno de hoy (asignacion_turno + turno). */
    public RecepcionistaDto obtenerRecepcionista() {
        Usuario u = usuarios.findById(usuarioActual.id())
                .orElseThrow(() -> new IllegalStateException("El usuario de la sesión ya no existe"));

        Turno turno = turnoDeHoy(u.getId());
        LocalTime ahora = LocalTime.now();
        boolean enTurno = turno != null && !ahora.isBefore(turno.getHoraInicio()) && ahora.isBefore(turno.getHoraFin());

        return new RecepcionistaDto(
                VentanillaApoyo.nombre(u),
                u.getNombres().trim().split("\\s+")[0],
                VentanillaApoyo.iniciales(u),
                rolesTexto(u),
                turno == null ? "" : nombreTurno(turno.getNombre()),
                turno == null ? "" : turno.getHoraFin().format(DateTimeFormatter.ofPattern("HH:mm")),
                enTurno);
    }

    /**
     * El turno que le toca hoy: de sus asignaciones vigentes para este día de la semana,
     * primero el que está en curso ahora; si ninguno lo está, el primero del día. Null si hoy no trabaja.
     */
    private Turno turnoDeHoy(Long usuarioId) {
        LocalDate hoy = LocalDate.now();
        LocalTime ahora = LocalTime.now();
        AsignacionTurno.Dia dia = AsignacionTurno.Dia.values()[hoy.getDayOfWeek().getValue() - 1];   // LUNES = 1

        List<Turno> deHoy = asignaciones.findConTurnoByUsuarioIdAndDiaSemana(usuarioId, dia).stream()
                .filter(a -> !a.getFechaInicio().isAfter(hoy))
                .filter(a -> a.getFechaFin() == null || !a.getFechaFin().isBefore(hoy))
                .map(AsignacionTurno::getTurno)
                .sorted(Comparator.comparing(Turno::getHoraInicio))
                .toList();
        return deHoy.stream()
                .filter(t -> !ahora.isBefore(t.getHoraInicio()) && ahora.isBefore(t.getHoraFin()))
                .findFirst()
                .orElse(deHoy.isEmpty() ? null : deHoy.get(0));
    }

    /** En la base el turno se llama MANANA o TARDE; en pantalla, "Mañana" o "Tarde". */
    private static String nombreTurno(String nombre) {
        if ("MANANA".equalsIgnoreCase(nombre)) {
            return "Mañana";
        }
        return nombre.substring(0, 1).toUpperCase(ES) + nombre.substring(1).toLowerCase(ES);
    }

    private static List<String> rolesTexto(Usuario u) {
        Set<Rol.Nombre> suyos = u.getRoles().stream().map(Rol::getNombre).collect(Collectors.toSet());
        List<String> lista = new ArrayList<>();
        if (suyos.contains(Rol.Nombre.RECEPCIONISTA)) {
            lista.add("Recepcionista");
        }
        if (suyos.contains(Rol.Nombre.LECTOR)) {
            lista.add("Lector");
        }
        if (suyos.contains(Rol.Nombre.ADMIN)) {
            lista.add("Admin");
        }
        return lista;
    }

    // --------------------------------------------------------------- resumen
    /** Los números del panel. Todos se cuentan en la base en el momento. */
    public ResumenVentanillaDto resumen() {
        LocalDate hoy = LocalDate.now();
        List<Multa> pendientes = multas.findByEstado(Multa.Estado.PENDIENTE);

        return new ResumenVentanillaDto(
                (int) prestamos.countByFechaPrestamo(hoy),
                (int) prestamos.countByFechaPrestamo(hoy.minusDays(1)),
                (int) prestamos.countByEstadoAndFechaDevolucion(Prestamo.Estado.DEVUELTO, hoy),
                (int) prestamos.countByEstadoInAndFechaLimite(ABIERTO, hoy),
                (int) reservas.countByEstado(Reserva.Estado.DISPONIBLE),
                (int) reservas.countByEstadoAndFechaVenceBetween(Reserva.Estado.DISPONIBLE,
                        hoy.atStartOfDay(), hoy.atTime(LocalTime.MAX)),
                pendientes.size(),
                pendientes.stream().map(Multa::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2),
                (int) ejemplares.countByEstado(Ejemplar.Estado.DISPONIBLE),
                (int) ejemplares.count());
    }

    // ------------------------------------------------- actividad y avisos
    /** Una operación con su hora exacta, para poder mezclarlas y ordenarlas. */
    private record Hecho(LocalDateTime cuando, String tipo, String titulo, String detalle, Usuario por) {
    }

    /** Lo último que pasó en ventanilla (préstamos, devoluciones, cobros y copias nuevas), lo más reciente primero. */
    public List<MovimientoDto> movimientos() {
        List<Hecho> hechos = new ArrayList<>();

        for (Prestamo p : prestamos.findTop5ByOrderByCreadoEnDesc()) {
            hechos.add(new Hecho(p.getCreadoEn(), "PRESTAMO", "Préstamo registrado",
                    p.getEjemplar().getLibro().getTitulo() + " · " + VentanillaApoyo.nombre(p.getUsuario()),
                    p.getEntregadoPor()));
        }
        for (Prestamo p : prestamos.findTop5ByEstadoOrderByDevueltoEnDesc(Prestamo.Estado.DEVUELTO)) {
            hechos.add(new Hecho(p.getDevueltoEn(), "DEVOLUCION", "Devolución completada",
                    p.getEjemplar().getLibro().getTitulo() + " · " + VentanillaApoyo.nombre(p.getUsuario()),
                    p.getRecibidoPor()));
        }
        for (Multa m : multas.findTop5ByEstadoOrderByCobradoEnDesc(Multa.Estado.PAGADA)) {
            hechos.add(new Hecho(m.getCobradoEn(), "MULTA", "Multa cobrada",
                    "S/ " + m.getMonto().setScale(2).toPlainString() + " · " + VentanillaApoyo.nombre(m.getPrestamo().getUsuario()),
                    m.getCobradoPor()));
        }
        for (Ejemplar e : ejemplares.findTop5ByOrderByFechaIngresoDesc()) {
            hechos.add(new Hecho(e.getFechaIngreso(), "EJEMPLAR", "Ejemplar añadido",
                    e.getLibro().getTitulo() + " · " + e.getCodigoBarras(), e.getRegistradoPor()));
        }

        return hechos.stream()
                .filter(h -> h.cuando() != null)
                .sorted(Comparator.comparing(Hecho::cuando).reversed())
                .limit(MAX_MOVIMIENTOS)
                .map(h -> new MovimientoDto(h.tipo(), h.titulo(), h.detalle(), hace(h.cuando()),
                        h.por() == null ? "" : VentanillaApoyo.nombre(h.por())))
                .toList();
    }

    /** "Hace 12 min", "Hace 3 h", "Ayer", "Hace 5 días". */
    private static String hace(LocalDateTime cuando) {
        long minutos = Math.max(0, Duration.between(cuando, LocalDateTime.now()).toMinutes());
        if (minutos < 1) {
            return "Hace un momento";
        }
        if (minutos < 60) {
            return "Hace " + minutos + " min";
        }
        if (minutos < 24 * 60) {
            return "Hace " + (minutos / 60) + " h";
        }
        long dias = minutos / (24 * 60);
        return dias == 1 ? "Ayer" : "Hace " + dias + " días";
    }

    /**
     * Avisos de la campana y del panel. Solo aparece el aviso si hay algo que atender,
     * y cada uno dice A QUIÉN se refiere (lector y libro), no solo cuántos son.
     */
    public List<AvisoVentanillaDto> avisos() {
        LocalDate hoy = LocalDate.now();
        List<AvisoVentanillaDto> avisos = new ArrayList<>();

        // 1) Libros apartados que esperan a su lector (reserva DISPONIBLE, 24 h para recoger)
        List<Reserva> porRecoger = reservas.findConTodoByEstado(Reserva.Estado.DISPONIBLE);
        if (!porRecoger.isEmpty()) {
            avisos.add(new AvisoVentanillaDto("RESERVA",
                    porRecoger.size() == 1 ? "1 reserva pendiente de recojo" : porRecoger.size() + " reservas pendientes de recojo",
                    "Apartado: " + resumir(porRecoger.stream()
                            .sorted(Comparator.comparing(Reserva::getFechaVence, Comparator.nullsLast(Comparator.naturalOrder())))
                            .map(r -> "«" + r.getLibro().getTitulo() + "» para " + VentanillaApoyo.nombre(r.getUsuario()))
                            .toList()) + ". Cada lector tiene 24 horas para recoger el suyo.",
                    "Gestionar reservas", "/recepcion/reservas"));
        }

        // Todos los préstamos sin devolver, del más atrasado al que vence más tarde
        List<Prestamo> abiertos = prestamos.findParaListaByEstadoIn(ABIERTO).stream()
                .sorted(Comparator.comparing(Prestamo::getFechaLimite)).toList();

        // 2) Vencidos sin devolver
        List<Prestamo> vencidos = abiertos.stream().filter(p -> p.getFechaLimite().isBefore(hoy)).toList();
        if (!vencidos.isEmpty()) {
            boolean hayBloqueo = vencidos.stream().anyMatch(p -> VentanillaApoyo.diasRetraso(p) >= DIAS_BLOQUEO);
            avisos.add(new AvisoVentanillaDto("BLOQUEO",
                    vencidos.size() == 1 ? "1 préstamo vencido sin devolver" : vencidos.size() + " préstamos vencidos sin devolver",
                    resumir(vencidos.stream().map(p -> {
                        int dias = VentanillaApoyo.diasRetraso(p);
                        return VentanillaApoyo.nombre(p.getUsuario()) + " tiene «" + p.getEjemplar().getLibro().getTitulo()
                                + "» con " + dias + (dias == 1 ? " día" : " días") + " de retraso";
                    }).toList()) + "."
                            + (hayBloqueo ? " Con 3 días o más de retraso la cuenta del lector queda bloqueada."
                                          : " Ninguno llega todavía a los 3 días que bloquean la cuenta."),
                    "Ver préstamos vencidos", "/recepcion/prestamos/lista?filtro=VENCIDOS"));
        }

        // 3) Multas por cobrar (de libros ya devueltos), agrupadas por lector
        List<Multa> pendientes = multas.findConLectorByEstado(Multa.Estado.PENDIENTE);
        if (!pendientes.isEmpty()) {
            Map<Long, String> nombreDe = new LinkedHashMap<>();
            Map<Long, BigDecimal> debeDe = new LinkedHashMap<>();
            for (Multa m : pendientes) {
                Usuario u = m.getPrestamo().getUsuario();
                nombreDe.putIfAbsent(u.getId(), VentanillaApoyo.nombre(u));
                debeDe.merge(u.getId(), m.getMonto(), BigDecimal::add);
            }
            BigDecimal suma = pendientes.stream().map(Multa::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
            avisos.add(new AvisoVentanillaDto("MULTAS",
                    pendientes.size() == 1 ? "1 multa por cobrar" : pendientes.size() + " multas por cobrar",
                    resumir(debeDe.entrySet().stream()
                            .sorted(Map.Entry.<Long, BigDecimal>comparingByValue().reversed())
                            .map(e -> nombreDe.get(e.getKey()) + " debe S/ " + e.getValue().setScale(2).toPlainString())
                            .toList()) + ". En total: S/ " + suma.setScale(2).toPlainString() + ".",
                    "Cobrar multas", "/recepcion/multas"));
        }

        // 4) Devoluciones de los próximos 2 días
        List<Prestamo> proximas = abiertos.stream()
                .filter(p -> !p.getFechaLimite().isBefore(hoy) && !p.getFechaLimite().isAfter(hoy.plusDays(2))).toList();
        if (!proximas.isEmpty()) {
            avisos.add(new AvisoVentanillaDto("DEVOLUCIONES",
                    proximas.size() == 1 ? "1 devolución próxima" : proximas.size() + " devoluciones próximas",
                    resumir(proximas.stream().map(p -> VentanillaApoyo.nombre(p.getUsuario()) + " debe devolver «"
                            + p.getEjemplar().getLibro().getTitulo() + "» " + cuando(p.getFechaLimite(), hoy)).toList()) + ".",
                    "Ver préstamos por vencer", "/recepcion/prestamos/lista?filtro=POR_VENCER"));
        }
        return avisos;
    }

    /** Une hasta 3 frases con punto y coma; si hay más, termina con "y N más". */
    private static String resumir(List<String> frases) {
        int max = 3;
        String texto = String.join("; ", frases.subList(0, Math.min(max, frases.size())));
        return frases.size() > max ? texto + "; y " + (frases.size() - max) + " más" : texto;
    }

    /** "hoy", "mañana" o "el 9 oct". */
    private static String cuando(LocalDate fecha, LocalDate hoy) {
        if (fecha.equals(hoy)) {
            return "hoy";
        }
        if (fecha.equals(hoy.plusDays(1))) {
            return "mañana";
        }
        return "el " + fecha.format(DateTimeFormatter.ofPattern("d MMM", ES)).replace(".", "");
    }

    // --------------------------------------------------------------- textos
    public String saludo() {
        int hora = LocalTime.now().getHour();
        return hora < 12 ? "Buen día" : (hora < 19 ? "Buenas tardes" : "Buenas noches");
    }

    public String hoyTexto() {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", ES));
    }
}