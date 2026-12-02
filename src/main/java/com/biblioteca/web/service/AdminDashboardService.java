package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.AdminCatalogoDto.Stock;
import com.biblioteca.web.dto.AdminDashboardDto.EstadoCatalogo;
import com.biblioteca.web.dto.AdminDashboardDto.Kpis;
import com.biblioteca.web.dto.AdminDashboardDto.LibroSolicitado;
import com.biblioteca.web.dto.AdminDashboardDto.PuntoMes;
import com.biblioteca.web.dto.AdminDashboardDto.Recepcionista;
import com.biblioteca.web.dto.AdminDashboardDto.ResumenReportes;
import com.biblioteca.web.dto.AdminDashboardDto.Seccion;
import com.biblioteca.web.dto.AdminDashboardDto.Turno;
import com.biblioteca.web.entity.AsignacionTurno;
import com.biblioteca.web.entity.Libro;
import com.biblioteca.web.entity.Multa;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.entity.Rol;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.AsignacionTurnoRepository;
import com.biblioteca.web.repository.EjemplarRepository;
import com.biblioteca.web.repository.LibroRepository;
import com.biblioteca.web.repository.MultaRepository;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.ReservaRepository;
import com.biblioteca.web.repository.TurnoRepository;
import com.biblioteca.web.repository.UsuarioRepository;

/**
 * Dashboard y reportes del Administrador, con DATOS REALES de la base.
 *
 *  - KPI:               prestamo (ACTIVO / VENCIDO), reserva (EN_COLA / DISPONIBLE), multa (PENDIENTE), usuario (estado).
 *  - Actividad:         préstamos (fecha_prestamo) y devoluciones (fecha_devolucion) de los últimos 7 meses.
 *  - Más solicitados:   préstamos agrupados por libro.
 *  - Por sección:       préstamos agrupados por ubicacion.seccion del ejemplar.
 *  - Por recepcionista: prestamo.entregado_por / recibido_por, multa.cobrado_por y ejemplar.registrado_por.
 *  - Por turno:         cada operación se cuenta en el turno cuyo horario incluye la HORA en que se hizo
 *                       (prestamo.creado_en, prestamo.devuelto_en, multa.cobrado_en, ejemplar.fecha_ingreso).
 *
 * El "período" de los reportes puede ser: mes (desde el día 1 del mes actual), anio (desde el 1 de enero) o todo.
 */
@Service
@Transactional(readOnly = true)
public class AdminDashboardService {

    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final int TONOS = 6;                                    // colores de tapa: adm-cover--1 ... adm-cover--6
    private static final LocalDate INICIO_DE_TODO = LocalDate.of(2000, 1, 1);
    private static final List<com.biblioteca.web.entity.Prestamo.Estado> ABIERTO = VentanillaApoyo.PRESTAMO_ABIERTO;

    private final AdminCatalogoService catalogo;
    private final PrestamoRepository prestamos;
    private final ReservaRepository reservas;
    private final MultaRepository multas;
    private final UsuarioRepository usuarios;
    private final EjemplarRepository ejemplares;
    private final LibroRepository libros;
    private final TurnoRepository turnos;
    private final AsignacionTurnoRepository asignaciones;

    public AdminDashboardService(AdminCatalogoService catalogo, PrestamoRepository prestamos, ReservaRepository reservas,
                                 MultaRepository multas, UsuarioRepository usuarios, EjemplarRepository ejemplares,
                                 LibroRepository libros, TurnoRepository turnos, AsignacionTurnoRepository asignaciones) {
        this.catalogo = catalogo;
        this.prestamos = prestamos;
        this.reservas = reservas;
        this.multas = multas;
        this.usuarios = usuarios;
        this.ejemplares = ejemplares;
        this.libros = libros;
        this.turnos = turnos;
        this.asignaciones = asignaciones;
    }

    // ================================================================= PERÍODO
    /** "mes", "anio" o "todo" (cualquier otro valor se toma como "mes"). */
    public static String periodo(String valor) {
        return "anio".equals(valor) || "todo".equals(valor) ? valor : "mes";
    }

    public static LocalDate desde(String periodo) {
        LocalDate hoy = LocalDate.now();
        return switch (periodo(periodo)) {
            case "anio" -> hoy.withDayOfYear(1);
            case "todo" -> INICIO_DE_TODO;
            default -> hoy.withDayOfMonth(1);
        };
    }

    public static String periodoTexto(String periodo) {
        return switch (periodo(periodo)) {
            case "anio" -> "Este año";
            case "todo" -> "Desde el inicio";
            default -> "Este mes";
        };
    }

    // ================================================================ DASHBOARD
    public Kpis kpis() {
        LocalDate hoy = LocalDate.now();
        int activos = (int) prestamos.countByEstadoIn(ABIERTO);
        int vencidos = (int) prestamos.countByEstadoInAndFechaLimiteBefore(ABIERTO, hoy);
        int enCola = (int) reservas.countByEstado(Reserva.Estado.EN_COLA);
        int porRecoger = (int) reservas.countByEstado(Reserva.Estado.DISPONIBLE);
        List<Multa> pendientes = multas.findByEstado(Multa.Estado.PENDIENTE);
        BigDecimal deuda = pendientes.stream().map(Multa::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
        int bloqueadas = (int) usuarios.countByEstado(Usuario.Estado.BLOQUEADO);
        int permanentes = (int) usuarios.countByEstado(Usuario.Estado.BLOQUEADO_PERMANENTE);
        return new Kpis(activos, vencidos, enCola, porRecoger, deuda.setScale(2), pendientes.size(),
                bloqueadas + permanentes, permanentes);
    }

    public EstadoCatalogo estadoCatalogo() {
        Stock s = catalogo.stock();
        int total = Math.max(1, s.total());
        int pctDisp = Math.round(s.disponibles() * 100f / total);
        int pctPrest = Math.round(s.prestados() * 100f / total);
        return new EstadoCatalogo(s.total(), s.disponibles(), s.prestados(), s.danados(), pctDisp, pctPrest);
    }

    /** Últimos 7 meses (el actual incluido): préstamos y devoluciones de cada mes. */
    public List<PuntoMes> actividad() {
        YearMonth primero = YearMonth.now().minusMonths(6);
        LocalDate desde = primero.atDay(1);
        Map<YearMonth, Long> porMesPrestamos = porMes(prestamos.fechasPrestamoDesde(desde));
        Map<YearMonth, Long> porMesDevoluciones = porMes(prestamos.fechasDevolucionDesde(desde));

        int max = 1;                                                        // evita dividir entre 0 si no hay datos
        for (int i = 0; i < 7; i++) {
            YearMonth m = primero.plusMonths(i);
            max = Math.max(max, (int) Math.max(porMesPrestamos.getOrDefault(m, 0L), porMesDevoluciones.getOrDefault(m, 0L)));
        }
        List<PuntoMes> puntos = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            YearMonth m = primero.plusMonths(i);
            int p = porMesPrestamos.getOrDefault(m, 0L).intValue();
            int d = porMesDevoluciones.getOrDefault(m, 0L).intValue();
            String nombre = m.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
            nombre = nombre.substring(0, 1).toUpperCase(ES) + nombre.substring(1);
            puntos.add(new PuntoMes(nombre, p, d, Math.round(p * 100f / max), Math.round(d * 100f / max)));
        }
        return puntos;
    }

    private static Map<YearMonth, Long> porMes(List<LocalDate> fechas) {
        return fechas.stream().collect(Collectors.groupingBy(YearMonth::from, Collectors.counting()));
    }

    /** Libros más prestados de todo el historial. */
    public List<LibroSolicitado> masSolicitados(int cantidad) {
        return masSolicitados(cantidad, "todo");
    }

    /** Libros más prestados en el período. */
    public List<LibroSolicitado> masSolicitados(int cantidad, String periodo) {
        List<Object[]> filas = prestamos.contarPorLibroDesde(desde(periodo));
        List<Object[]> top = filas.subList(0, Math.min(cantidad, filas.size()));
        List<Long> ids = top.stream().map(f -> (Long) f[0]).toList();
        Map<Long, Libro> porId = libros.findAllById(ids).stream().collect(Collectors.toMap(Libro::getId, Function.identity()));

        List<LibroSolicitado> lista = new ArrayList<>();
        int puesto = 1;
        for (Object[] f : top) {
            Libro l = porId.get((Long) f[0]);
            if (l == null) {
                continue;
            }
            lista.add(new LibroSolicitado(puesto++, l.getTitulo(), CatalogoService.autores(l.getAutores()),
                    ((Number) f[1]).intValue(), (int) (l.getId() % TONOS) + 1, l.getPortadaUrl()));
        }
        return lista;
    }

    // ================================================================= REPORTES
    /** Tarjetas de arriba de Reportes: siempre del mes actual, comparadas con el mes anterior. */
    public ResumenReportes resumenReportes() {
        LocalDate inicioMes = LocalDate.now().withDayOfMonth(1);
        LocalDate inicioAnterior = inicioMes.minusMonths(1);

        List<LocalDate> fechas = prestamos.fechasPrestamoDesde(inicioAnterior);
        int actual = (int) fechas.stream().filter(f -> !f.isBefore(inicioMes)).count();
        int anterior = fechas.size() - actual;

        long nuevos = usuarios.contarConRolDesde(Rol.Nombre.LECTOR, inicioMes.atStartOfDay());
        long nuevosAntes = usuarios.contarConRolDesde(Rol.Nombre.LECTOR, inicioAnterior.atStartOfDay()) - nuevos;

        int devoluciones = prestamos.fechasDevolucionDesde(inicioMes).size();
        long aTiempo = prestamos.contarDevolucionesATiempoDesde(inicioMes);
        String puntualidad = devoluciones == 0 ? "Sin devoluciones este mes"
                : String.format(ES, "%.1f%% a tiempo", aTiempo * 100.0 / devoluciones);

        int reservasActivas = (int) (reservas.countByEstado(Reserva.Estado.EN_COLA)
                + reservas.countByEstado(Reserva.Estado.DISPONIBLE));

        return new ResumenReportes(actual, variacion(actual, anterior, "vs. mes anterior"), (int) nuevos,
                variacion(nuevos, nuevosAntes, "vs. mes anterior"), devoluciones, puntualidad, reservasActivas);
    }

    /** "+12.5% vs. mes anterior" (o un texto claro si el mes anterior fue 0). */
    private static String variacion(long actual, long anterior, String sufijo) {
        if (anterior == 0) {
            return actual == 0 ? "Sin cambios " + sufijo : "Sin datos del mes anterior";
        }
        return String.format(ES, "%+.1f%% %s", (actual - anterior) * 100.0 / anterior, sufijo);
    }

    /** Participación de cada sección (ubicacion.seccion) en los préstamos del período. */
    public List<Seccion> prestamosPorSeccion(String periodo) {
        List<Object[]> filas = prestamos.contarPorSeccionDesde(desde(periodo));
        long total = filas.stream().mapToLong(f -> ((Number) f[1]).longValue()).sum();
        if (total == 0) {
            return List.of();
        }
        List<Seccion> lista = new ArrayList<>();
        for (Object[] f : filas) {
            lista.add(new Seccion((String) f[0], Math.round(((Number) f[1]).longValue() * 100f / total)));
        }
        return lista;
    }

    /** Lo que hizo cada recepcionista en el período (incluye a quien ya no tiene el rol pero registró operaciones). */
    public List<Recepcionista> desempenoRecepcionistas(String periodo) {
        LocalDate d = desde(periodo);
        LocalDateTime dt = d.atStartOfDay();
        Map<Long, Long> entregas = mapa(prestamos.contarEntregasPorPersonaDesde(d));
        Map<Long, Long> recepciones = mapa(prestamos.contarRecepcionesPorPersonaDesde(d));
        Map<Long, Long> ingresos = mapa(ejemplares.contarIngresosPorPersonaDesde(dt));
        Map<Long, Long> cobros = new HashMap<>();
        Map<Long, BigDecimal> montos = new HashMap<>();
        for (Object[] f : multas.contarCobrosPorPersonaDesde(Multa.Estado.PAGADA, dt)) {
            cobros.put((Long) f[0], ((Number) f[1]).longValue());
            montos.put((Long) f[0], (BigDecimal) f[2]);
        }

        // Personal de recepción + cualquiera que aparezca en las operaciones (por ejemplo, un admin que atendió)
        Set<Long> ids = new LinkedHashSet<>();
        List<Usuario> personal = usuarios.findByRolesNombre(Rol.Nombre.RECEPCIONISTA);
        personal.forEach(u -> ids.add(u.getId()));
        ids.addAll(entregas.keySet());
        ids.addAll(recepciones.keySet());
        ids.addAll(ingresos.keySet());
        ids.addAll(cobros.keySet());
        Map<Long, Usuario> porId = usuarios.findAllById(ids).stream()
                .collect(Collectors.toMap(Usuario::getId, Function.identity()));

        Map<Long, List<AsignacionTurno>> horario = asignacionesVigentesPorUsuario();
        List<Recepcionista> lista = new ArrayList<>();
        for (Long id : ids) {
            Usuario u = porId.get(id);
            if (u == null) {
                continue;
            }
            List<AsignacionTurno> suyas = horario.getOrDefault(id, List.of());
            String turno = suyas.stream().map(a -> a.getTurno())
                    .sorted(Comparator.comparing(com.biblioteca.web.entity.Turno::getHoraInicio))
                    .map(t -> EquipoApoyo.nombreTurno(t.getNombre())).distinct().collect(Collectors.joining(" / "));
            Set<AsignacionTurno.Dia> dias = EnumSet.noneOf(AsignacionTurno.Dia.class);
            suyas.forEach(a -> dias.add(a.getDiaSemana()));
            lista.add(new Recepcionista(VentanillaApoyo.nombre(u), turno.isEmpty() ? "Sin turno" : turno,
                    EquipoApoyo.diasTexto(dias),
                    entregas.getOrDefault(id, 0L).intValue(), recepciones.getOrDefault(id, 0L).intValue(),
                    cobros.getOrDefault(id, 0L).intValue(), montos.getOrDefault(id, BigDecimal.ZERO).setScale(2),
                    ingresos.getOrDefault(id, 0L).intValue()));
        }
        lista.sort(Comparator.comparingInt((Recepcionista r) -> r.prestamos() + r.devoluciones()).reversed()
                .thenComparing(Recepcionista::nombre));
        return lista;
    }

    /** Cada operación del período se cuenta en el turno cuyo horario incluye la hora en que se hizo. */
    public List<Turno> desempenoTurnos(String periodo) {
        LocalDate d = desde(periodo);
        LocalDateTime dt = d.atStartOfDay();
        List<com.biblioteca.web.entity.Turno> lista = turnos.findAllByOrderByHoraInicioAsc();
        List<LocalTime> horasPrestamo = horas(prestamos.momentosPrestamoDesde(d));
        List<LocalTime> horasDevolucion = horas(prestamos.momentosDevolucionDesde(d));
        List<LocalTime> horasIngreso = horas(ejemplares.momentosIngresoDesde(dt));
        List<Object[]> cobros = multas.cobrosDesde(Multa.Estado.PAGADA, dt);

        Map<Long, List<AsignacionTurno>> horario = asignacionesVigentesPorUsuario();
        List<Turno> resultado = new ArrayList<>();
        for (com.biblioteca.web.entity.Turno t : lista) {
            int personas = (int) horario.values().stream()
                    .filter(suyas -> suyas.stream().anyMatch(a -> a.getTurno().getId().equals(t.getId()))).count();
            int cobrosTurno = 0;
            BigDecimal monto = BigDecimal.ZERO;
            for (Object[] c : cobros) {
                if (EquipoApoyo.dentro(t, ((LocalDateTime) c[0]).toLocalTime())) {
                    cobrosTurno++;
                    monto = monto.add((BigDecimal) c[1]);
                }
            }
            resultado.add(new Turno(EquipoApoyo.nombreTurno(t.getNombre()), EquipoApoyo.horario(t), personas,
                    contar(horasPrestamo, t), contar(horasDevolucion, t), cobrosTurno, monto.setScale(2),
                    contar(horasIngreso, t)));
        }
        return resultado;
    }

    // ================================================================ AYUDANTES
    /** Asignaciones que valen hoy o más adelante, agrupadas por recepcionista (usuario_id). */
    private Map<Long, List<AsignacionTurno>> asignacionesVigentesPorUsuario() {
        LocalDate hoy = LocalDate.now();
        return asignaciones.todasConTurno().stream()
                .filter(a -> EquipoApoyo.vigente(a, hoy))
                .collect(Collectors.groupingBy(a -> a.getUsuario().getId()));
    }

    private static Map<Long, Long> mapa(List<Object[]> filas) {
        Map<Long, Long> m = new HashMap<>();
        for (Object[] f : filas) {
            m.put((Long) f[0], ((Number) f[1]).longValue());
        }
        return m;
    }

    private static List<LocalTime> horas(Collection<LocalDateTime> momentos) {
        return momentos.stream().filter(m -> m != null).map(LocalDateTime::toLocalTime).toList();
    }

    private static int contar(List<LocalTime> horas, com.biblioteca.web.entity.Turno t) {
        return (int) horas.stream().filter(h -> EquipoApoyo.dentro(t, h)).count();
    }
}
