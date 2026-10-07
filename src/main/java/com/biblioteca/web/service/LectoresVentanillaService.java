package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.DetalleLectorConsultaDto;
import com.biblioteca.web.dto.LectorConsultaDto;
import com.biblioteca.web.dto.PrestamoConsultaDto;
import com.biblioteca.web.dto.ReservaConsultaDto;
import com.biblioteca.web.dto.ResumenLectoresDto;
import com.biblioteca.web.entity.Libro;
import com.biblioteca.web.entity.Multa;
import com.biblioteca.web.entity.Prestamo;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.entity.Rol;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.MultaRepository;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.ReservaRepository;
import com.biblioteca.web.repository.UsuarioRepository;

/**
 * Consulta de lectores en ventanilla (SOLO LECTURA), con datos reales.
 * La recepcionista no crea ni bloquea cuentas: solo consulta. El bloqueo permanente lo levanta el Administrador.
 * Muestra a los usuarios con rol LECTOR, con sus préstamos abiertos, sus reservas en curso y lo que deben hoy.
 */
@Service
@Transactional(readOnly = true)
public class LectoresVentanillaService {

    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d MMM yyyy", ES);
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("d MMM, HH:mm", ES);

    private final UsuarioRepository usuarios;
    private final PrestamoRepository prestamos;
    private final ReservaRepository reservas;
    private final MultaRepository multas;

    public LectoresVentanillaService(UsuarioRepository usuarios, PrestamoRepository prestamos,
                                     ReservaRepository reservas, MultaRepository multas) {
        this.usuarios = usuarios;
        this.prestamos = prestamos;
        this.reservas = reservas;
        this.multas = multas;
    }

    public ResumenLectoresDto resumen() {
        List<LectorConsultaDto> todos = lectores(null, null);
        return new ResumenLectoresDto(todos.size(),
                (int) todos.stream().filter(l -> "ACTIVO".equals(l.estado())).count(),
                (int) todos.stream().filter(LectorConsultaDto::bloqueado).count(),
                (int) todos.stream().filter(LectorConsultaDto::tieneDeuda).count());
    }

    /** q busca en nombre, DNI, N° de lector y correo. estado: ACTIVOS | BLOQUEADOS | CON_MULTA | INACTIVO | null (todos). */
    public List<LectorConsultaDto> lectores(String q, String estado) {
        String texto = CatalogoService.normalizar(q);

        // Tres consultas para todos los lectores a la vez (en lugar de tres por cada lector)
        Map<Long, List<Prestamo>> prestamosDe = new HashMap<>();
        for (Prestamo p : prestamos.findConTodoByEstadoIn(VentanillaApoyo.PRESTAMO_ABIERTO)) {
            prestamosDe.computeIfAbsent(p.getUsuario().getId(), k -> new ArrayList<>()).add(p);
        }
        Map<Long, List<Reserva>> reservasDe = new HashMap<>();
        for (Reserva.Estado e : List.of(Reserva.Estado.DISPONIBLE, Reserva.Estado.EN_COLA)) {
            for (Reserva r : reservas.findConTodoByEstado(e)) {
                reservasDe.computeIfAbsent(r.getUsuario().getId(), k -> new ArrayList<>()).add(r);
            }
        }
        Map<Long, BigDecimal> multaPendienteDe = new HashMap<>();
        Set<Long> prestamosConMulta = new HashSet<>();
        for (Multa m : multas.findConLectorByEstado(Multa.Estado.PENDIENTE)) {
            multaPendienteDe.merge(m.getPrestamo().getUsuario().getId(), m.getMonto(), BigDecimal::add);
            prestamosConMulta.add(m.getPrestamo().getId());
        }

        return usuarios.findByRolesNombre(Rol.Nombre.LECTOR).stream()
                .map(u -> aDto(u, prestamosDe.getOrDefault(u.getId(), List.of()),
                        reservasDe.getOrDefault(u.getId(), List.of()),
                        multaPendienteDe.getOrDefault(u.getId(), BigDecimal.ZERO), prestamosConMulta))
                .filter(l -> estado == null || estado.isBlank() || switch (estado) {
                    case "ACTIVOS", "ACTIVO" -> "ACTIVO".equals(l.estado());
                    case "BLOQUEADOS" -> l.bloqueado();
                    case "CON_MULTA" -> l.tieneDeuda();
                    default -> l.estado().equals(estado);
                })
                .filter(l -> texto.isEmpty() || CatalogoService.normalizar(
                        l.nombre() + " " + l.dni() + " " + l.numeroLector() + " " + l.correo()).contains(texto))
                .sorted(Comparator.comparing(l -> CatalogoService.normalizar(l.nombre())))
                .toList();
    }

    /**
     * La ficha de un lector para la ventana emergente: sus datos, sus préstamos abiertos y sus reservas en curso.
     * Devuelve DetalleLectorConsultaDto porque es lo que lee la plantilla (detalle.lector, detalle.prestamos, detalle.reservas).
     */
    public Optional<DetalleLectorConsultaDto> detalle(Long id) {
        return lectores(null, null).stream().filter(l -> l.id().equals(id)).findFirst()
                .map(l -> new DetalleLectorConsultaDto(l, l.prestamos(), l.reservas()));
    }

    // ------------------------------------------------------------------ helpers
    /**
     * deuda = multas PENDIENTE (tabla multa) + lo que van acumulando los préstamos vencidos
     * que todavía no devuelve (S/ 4 por día), sin contar dos veces un mismo préstamo.
     */
    private LectorConsultaDto aDto(Usuario u, List<Prestamo> suyos, List<Reserva> susReservas,
                                   BigDecimal multaPendiente, Set<Long> prestamosConMulta) {
        BigDecimal deuda = multaPendiente;
        List<PrestamoConsultaDto> listaPrestamos = new ArrayList<>();
        for (Prestamo p : suyos.stream().sorted(Comparator.comparing(Prestamo::getFechaLimite)).toList()) {
            int retraso = VentanillaApoyo.diasRetraso(p);
            if (retraso > 0 && !prestamosConMulta.contains(p.getId())) {
                deuda = deuda.add(VentanillaApoyo.MULTA_POR_DIA.multiply(BigDecimal.valueOf(retraso)));
            }
            Libro libro = p.getEjemplar().getLibro();
            listaPrestamos.add(new PrestamoConsultaDto(libro.getTitulo(), CatalogoService.autores(libro.getAutores()),
                    p.getEjemplar().getCodigoBarras(), fecha(p.getFechaPrestamo().atStartOfDay()),
                    fecha(p.getFechaLimite().atStartOfDay()), retraso > 0 ? "VENCIDO" : "ACTIVO", retraso));
        }

        List<ReservaConsultaDto> listaReservas = susReservas.stream()
                .sorted(Comparator.comparing(Reserva::getFechaReserva))
                .map(r -> new ReservaConsultaDto(r.getLibro().getTitulo(),
                        CatalogoService.autores(r.getLibro().getAutores()), r.getEstado().name(), r.getPosicion(),
                        r.getFechaVence() == null ? null : FECHA_HORA.format(r.getFechaVence()).replace(".", "")))
                .toList();

        String numero = u.getCodigoQr() != null ? u.getCodigoQr()
                : LectorService.numeroLector(u.getFechaRegistro(), u.getId());
        return new LectorConsultaDto(u.getId(), VentanillaApoyo.nombre(u), numero, u.getDni(), u.getCorreo(),
                u.getTelefono(), u.getEstado().name(), u.getVecesBloqueado(), listaPrestamos.size(),
                deuda.setScale(2), fecha(u.getFechaRegistro()), listaPrestamos, listaReservas);
    }

    private static String fecha(LocalDateTime fecha) {
        return FECHA.format(fecha).replace(".", "");
    }
}
