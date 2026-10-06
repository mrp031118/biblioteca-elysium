package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.CobroMultaRegistradoDto;
import com.biblioteca.web.dto.DetalleLectorMultaDto;
import com.biblioteca.web.dto.DeudorMultaDto;
import com.biblioteca.web.dto.MultaCobradaDto;
import com.biblioteca.web.dto.MultaPendienteDto;
import com.biblioteca.web.dto.ResumenMultasDto;
import com.biblioteca.web.entity.Libro;
import com.biblioteca.web.entity.Multa;
import com.biblioteca.web.entity.Prestamo;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.MultaRepository;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.UsuarioRepository;
import com.biblioteca.web.security.UsuarioActual;

/**
 * Multas en ventanilla, con datos reales.
 *
 * Qué se cobra: las filas de la tabla multa en estado PENDIENTE (nacen al DEVOLVER un libro con retraso).
 * Un libro vencido que el lector todavía no devuelve aún no tiene fila: su multa sigue subiendo S/ 4 por día
 * y se cierra cuando lo devuelva.
 *
 * Desbloqueo (documento, flujo 3.2: "al devolver el libro y pagar la multa, la cuenta vuelve a ACTIVO"):
 *  - BLOQUEADO            -> ACTIVO, si después del cobro ya no debe nada ni retiene un libro con 3 días de retraso o más.
 *  - BLOQUEADO_PERMANENTE -> no cambia: solo el administrador puede levantarlo.
 */
@Service
@Transactional(readOnly = true)
public class MultaVentanillaService {

    public static final BigDecimal TARIFA_DIA = new BigDecimal("4.00");
    public static final int DIAS_BLOQUEO = 3;
    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", ES);

    /** ok + mensaje de error, o el cobro realizado. */
    public record Resultado(boolean ok, String mensaje, CobroMultaRegistradoDto cobro) {
    }

    private final VentanillaApoyo apoyo;
    private final UsuarioActual usuarioActual;
    private final UsuarioRepository usuarios;
    private final MultaRepository multas;
    private final PrestamoRepository prestamos;

    public MultaVentanillaService(VentanillaApoyo apoyo, UsuarioActual usuarioActual, UsuarioRepository usuarios,
                                  MultaRepository multas, PrestamoRepository prestamos) {
        this.apoyo = apoyo;
        this.usuarioActual = usuarioActual;
        this.usuarios = usuarios;
        this.multas = multas;
        this.prestamos = prestamos;
    }

    // ------------------------------------------------------------------ resumen
    /** Recaudado hoy por esta recepcionista, multas por cobrar (cantidad y suma) y cuentas bloqueadas por retraso. */
    public ResumenMultasDto resumen() {
        LocalDate hoy = LocalDate.now();
        BigDecimal recaudado = suma(multas.findByEstadoAndCobradoPorIdAndCobradoEnBetween(Multa.Estado.PAGADA,
                usuarioActual.id(), hoy.atStartOfDay(), hoy.atTime(LocalTime.MAX)));
        List<Multa> pendientes = multas.findByEstado(Multa.Estado.PENDIENTE);
        BigDecimal enCurso = enCurso().stream().map(DeudorMultaDto::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ResumenMultasDto(recaudado, pendientes.size(), suma(pendientes),
                (int) usuarios.countByEstado(Usuario.Estado.BLOQUEADO), enCurso.setScale(2));
    }

    // ------------------------------------------------------- lectores con deuda
    /** Lectores con multas PENDIENTE, primero el que más debe. */
    public List<DeudorMultaDto> deudores() {
        Map<Long, List<Multa>> porLector = new LinkedHashMap<>();
        for (Multa m : multas.findConLectorByEstado(Multa.Estado.PENDIENTE)) {
            porLector.computeIfAbsent(m.getPrestamo().getUsuario().getId(), k -> new ArrayList<>()).add(m);
        }
        List<DeudorMultaDto> lista = new ArrayList<>();
        for (List<Multa> suyas : porLector.values()) {
            Usuario u = suyas.get(0).getPrestamo().getUsuario();
            lista.add(new DeudorMultaDto(u.getId(), VentanillaApoyo.nombre(u), numero(u), u.getDni(), bloqueado(u),
                    suyas.size(), suma(suyas), suyas.stream().mapToInt(Multa::getDiasRetraso).max().orElse(0)));
        }
        lista.sort(Comparator.comparing(DeudorMultaDto::total).reversed());
        return lista;
    }

    // ------------------------------------------------------- multas en curso
    /**
     * Lectores con libros vencidos que TODAVÍA NO DEVUELVEN, primero el de mayor atraso.
     * Su multa sube S/ 4 por día y aún no se puede cobrar: se cierra cuando devuelven el libro.
     * (cantidad = libros vencidos · total = lo acumulado hasta hoy)
     */
    public List<DeudorMultaDto> enCurso() {
        Set<Long> yaConMulta = multas.findConLectorByEstado(Multa.Estado.PENDIENTE).stream()
                .map(m -> m.getPrestamo().getId()).collect(Collectors.toSet());

        Map<Long, List<Prestamo>> porLector = new LinkedHashMap<>();
        for (Prestamo p : prestamos.findConTodoByEstadoIn(VentanillaApoyo.PRESTAMO_ABIERTO)) {
            if (VentanillaApoyo.diasRetraso(p) > 0 && !yaConMulta.contains(p.getId())) {
                porLector.computeIfAbsent(p.getUsuario().getId(), k -> new ArrayList<>()).add(p);
            }
        }
        List<DeudorMultaDto> lista = new ArrayList<>();
        for (List<Prestamo> suyos : porLector.values()) {
            Usuario u = suyos.get(0).getUsuario();
            int dias = suyos.stream().mapToInt(VentanillaApoyo::diasRetraso).sum();
            lista.add(new DeudorMultaDto(u.getId(), VentanillaApoyo.nombre(u), numero(u), u.getDni(), bloqueado(u),
                    suyos.size(), VentanillaApoyo.MULTA_POR_DIA.multiply(BigDecimal.valueOf(dias)).setScale(2),
                    suyos.stream().mapToInt(VentanillaApoyo::diasRetraso).max().orElse(0)));
        }
        lista.sort(Comparator.comparingInt(DeudorMultaDto::maxDias).reversed());
        return lista;
    }

    // ------------------------------------------------------- multas ya cobradas
    /** Las últimas 20 multas cobradas en la biblioteca, la más reciente primero. */
    public List<MultaCobradaDto> cobradas() {
        return multas.findTop20ByEstadoOrderByCobradoEnDesc(Multa.Estado.PAGADA).stream()
                .map(m -> {
                    Usuario u = m.getPrestamo().getUsuario();
                    return new MultaCobradaDto(VentanillaApoyo.nombre(u), numero(u),
                            m.getPrestamo().getEjemplar().getLibro().getTitulo(), m.getDiasRetraso(), m.getMonto(),
                            m.getCobradoPor() == null ? "" : VentanillaApoyo.nombre(m.getCobradoPor()),
                            m.getCobradoEn() == null ? "" : fechaHora(m.getCobradoEn()));
                })
                .toList();
    }

    // ---------------------------------------------------------------- búsqueda
    /** Ficha de multas de un lector, buscándolo por DNI o por N° de lector. */
    public Optional<DetalleLectorMultaDto> buscar(String texto) {
        Usuario u = apoyo.buscarLector(texto);
        if (u == null) {
            return Optional.empty();
        }
        List<Multa> todas = multas.findConLibroByPrestamoUsuarioId(u.getId());

        List<MultaPendienteDto> pendientes = todas.stream()
                .filter(m -> m.getEstado() == Multa.Estado.PENDIENTE)
                .sorted(Comparator.comparing(m -> m.getPrestamo().getFechaLimite()))
                .map(this::aDto).toList();
        List<MultaPendienteDto> historial = todas.stream()
                .filter(m -> m.getEstado() == Multa.Estado.PAGADA)
                .sorted(Comparator.comparing(Multa::getCobradoEn).reversed())
                .limit(10)
                .map(this::aDto).toList();
        BigDecimal total = pendientes.stream().map(MultaPendienteDto::monto).reduce(BigDecimal.ZERO, BigDecimal::add);

        // Libros vencidos que aún no devuelve: su multa sigue creciendo, se muestra pero todavía no se cobra
        Set<Long> yaConMulta = todas.stream().map(m -> m.getPrestamo().getId()).collect(Collectors.toSet());
        List<MultaPendienteDto> enCurso = prestamos.findConLibroByUsuarioIdAndEstadoIn(u.getId(), VentanillaApoyo.PRESTAMO_ABIERTO)
                .stream()
                .filter(p -> VentanillaApoyo.diasRetraso(p) > 0 && !yaConMulta.contains(p.getId()))
                .sorted(Comparator.comparing(Prestamo::getFechaLimite))
                .map(p -> {
                    Libro libro = p.getEjemplar().getLibro();
                    int dias = VentanillaApoyo.diasRetraso(p);
                    return new MultaPendienteDto(p.getId(), libro.getTitulo(), CatalogoService.autores(libro.getAutores()),
                            p.getEjemplar().getCodigoBarras(), VentanillaApoyo.fecha(p.getFechaLimite()), "Sin devolver",
                            dias, VentanillaApoyo.MULTA_POR_DIA.multiply(BigDecimal.valueOf(dias)), null, null);
                })
                .toList();

        return Optional.of(new DetalleLectorMultaDto(u.getId(), VentanillaApoyo.nombre(u), numero(u), u.getDni(),
                bloqueado(u), u.getEstado() == Usuario.Estado.BLOQUEADO, total.setScale(2), pendientes, historial, enCurso));
    }

    // ------------------------------------------------------------------- cobro
    /**
     * Cobra TODAS las multas pendientes del lector (pago total) en una sola transacción y,
     * si corresponde, reactiva su cuenta. Queda registrado quién cobró y a qué hora.
     * montoMostrado es lo que vio la recepcionista al confirmar: si la deuda cambió, no se cobra.
     */
    @Transactional
    public Resultado cobrar(Long lectorId, BigDecimal montoMostrado) {
        // Se toma al lector: si llegan dos cobros a la vez (doble clic), el segundo espera y ya no encuentra deuda
        Usuario u = lectorId == null ? null : usuarios.bloquearPorId(lectorId).orElse(null);
        if (u == null) {
            return error("No se encontró al lector.");
        }
        List<Multa> pendientes = multas.findByPrestamoUsuarioIdAndEstado(u.getId(), Multa.Estado.PENDIENTE);
        if (pendientes.isEmpty()) {
            return error("Este lector no tiene multas pendientes (quizá ya se cobraron).");
        }
        BigDecimal total = suma(pendientes);
        if (montoMostrado == null || total.compareTo(montoMostrado) != 0) {
            return error("El monto adeudado cambió desde que abriste la confirmación. Revisa la deuda e inténtalo de nuevo.");
        }

        Usuario recepcionista = usuarios.findById(usuarioActual.id()).orElseThrow();
        LocalDateTime ahora = LocalDateTime.now();
        for (Multa m : pendientes) {
            m.setEstado(Multa.Estado.PAGADA);
            m.setCobradoPor(recepcionista);            // auditoría: quién cobró
            m.setCobradoEn(ahora);                     // y cuándo
        }

        boolean desbloqueada = false;
        String aviso = null;
        if (u.getEstado() == Usuario.Estado.BLOQUEADO) {
            Prestamo retenido = prestamoConBloqueo(u.getId());
            if (retenido == null) {
                u.setEstado(Usuario.Estado.ACTIVO);
                desbloqueada = true;
            } else {
                aviso = "La cuenta sigue bloqueada: todavía no devuelve «" + retenido.getEjemplar().getLibro().getTitulo()
                        + "», que lleva " + VentanillaApoyo.diasRetraso(retenido) + " días de retraso.";
            }
        } else if (u.getEstado() == Usuario.Estado.BLOQUEADO_PERMANENTE) {
            aviso = "La cuenta tiene un bloqueo permanente. Solo el Administrador puede levantarlo.";
        }

        return new Resultado(true, null, new CobroMultaRegistradoDto(VentanillaApoyo.nombre(u), numero(u),
                total.setScale(2), pendientes.size(), desbloqueada, VentanillaApoyo.nombre(recepcionista),
                fechaHora(ahora), aviso));
    }

    /** Un préstamo sin devolver con 3 días de retraso o más (el que mantiene bloqueada la cuenta), o null. */
    private Prestamo prestamoConBloqueo(Long usuarioId) {
        return prestamos.findByUsuarioIdAndEstadoIn(usuarioId, VentanillaApoyo.PRESTAMO_ABIERTO).stream()
                .filter(p -> VentanillaApoyo.diasRetraso(p) >= DIAS_BLOQUEO)
                .max(Comparator.comparingInt(VentanillaApoyo::diasRetraso))
                .orElse(null);
    }

    // ------------------------------------------------------------------ helpers
    private MultaPendienteDto aDto(Multa m) {
        Prestamo p = m.getPrestamo();
        Libro libro = p.getEjemplar().getLibro();
        return new MultaPendienteDto(m.getId(), libro.getTitulo(), CatalogoService.autores(libro.getAutores()),
                p.getEjemplar().getCodigoBarras(), VentanillaApoyo.fecha(p.getFechaLimite()),
                p.getFechaDevolucion() == null ? "Sin devolver" : VentanillaApoyo.fecha(p.getFechaDevolucion()),
                m.getDiasRetraso(), m.getMonto(),
                m.getCobradoPor() == null ? null : VentanillaApoyo.nombre(m.getCobradoPor()),
                m.getCobradoEn() == null ? null : fechaHora(m.getCobradoEn()));
    }

    private static BigDecimal suma(List<Multa> lista) {
        return lista.stream().map(Multa::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
    }

    private static boolean bloqueado(Usuario u) {
        return u.getEstado() == Usuario.Estado.BLOQUEADO || u.getEstado() == Usuario.Estado.BLOQUEADO_PERMANENTE;
    }

    private static String numero(Usuario u) {
        return u.getCodigoQr() != null ? u.getCodigoQr() : LectorService.numeroLector(u.getFechaRegistro(), u.getId());
    }

    private Resultado error(String msg) {
        return new Resultado(false, msg, null);
    }

    private static String fechaHora(LocalDateTime d) {
        return FECHA_HORA.format(d).replace(".", "");
    }
}
