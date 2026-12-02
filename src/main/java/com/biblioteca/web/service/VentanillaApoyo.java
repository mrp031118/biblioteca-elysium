package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.biblioteca.web.dto.EjemplarVentanillaDto;
import com.biblioteca.web.dto.LectorVentanillaDto;
import com.biblioteca.web.entity.Ejemplar;
import com.biblioteca.web.entity.Libro;
import com.biblioteca.web.entity.Multa;
import com.biblioteca.web.entity.Prestamo;
import com.biblioteca.web.entity.Rol;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.MultaRepository;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.UsuarioRepository;

/**
 * Lo que comparten las pantallas de ventanilla (préstamos y devoluciones):
 * buscar al lector, calcular lo que debe y armar los DTO que muestran las ventanas emergentes.
 * No abre transacciones: siempre se usa desde un servicio que ya tiene la suya.
 */
@Component
public class VentanillaApoyo {

    public static final BigDecimal MULTA_POR_DIA = new BigDecimal("4");       // regla: S/ 4 por día
    public static final List<Prestamo.Estado> PRESTAMO_ABIERTO = List.of(Prestamo.Estado.ACTIVO, Prestamo.Estado.VENCIDO);
    private static final Locale ES = Locale.forLanguageTag("es-PE");

    private final UsuarioRepository usuarios;
    private final PrestamoRepository prestamos;
    private final MultaRepository multas;

    public VentanillaApoyo(UsuarioRepository usuarios, PrestamoRepository prestamos, MultaRepository multas) {
        this.usuarios = usuarios;
        this.prestamos = prestamos;
        this.multas = multas;
    }

    /**
     * Busca al lector por lo que llega del QR del carné (N° de lector, ej. BN-2026-00003) o por su DNI.
     * Devuelve null si no existe o si esa cuenta no tiene el rol LECTOR.
     */
    public Usuario buscarLector(String texto) {
        String t = limpio(texto).toUpperCase(ES);
        if (t.isEmpty()) {
            return null;
        }
        Usuario u = t.matches("[0-9]{8}")
                ? usuarios.findByDni(t).orElse(null)
                : usuarios.findByCodigoQr(conGuiones(t)).orElse(null);
        boolean esLector = u != null && u.getRoles().stream().anyMatch(r -> r.getNombre() == Rol.Nombre.LECTOR);
        return esLector ? u : null;
    }

    /** Si escriben el N° de lector sin guiones (BN202600003) se los devuelve: BN-2026-00003. */
    private static String conGuiones(String t) {
        String s = t.replace(" ", "");
        return s.matches("BN[0-9]{9}") ? "BN-" + s.substring(2, 6) + "-" + s.substring(6) : s;
    }

    /** Días de retraso de un préstamo abierto, contados hasta hoy (0 si aún está en plazo). */
    public static int diasRetraso(Prestamo p) {
        return (int) Math.max(0, ChronoUnit.DAYS.between(p.getFechaLimite(), LocalDate.now()));
    }

    /**
     * Lo que el lector debe hoy: multas PENDIENTE de la tabla multa
     * + lo que van acumulando sus préstamos vencidos que todavía no devuelve (S/ 4 por día).
     */
    public BigDecimal deuda(Long usuarioId) {
        List<Multa> pendientes = multas.findByPrestamoUsuarioIdAndEstado(usuarioId, Multa.Estado.PENDIENTE);
        Set<Long> yaConMulta = pendientes.stream().map(m -> m.getPrestamo().getId()).collect(Collectors.toSet());

        BigDecimal total = pendientes.stream().map(Multa::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
        for (Prestamo p : prestamos.findByUsuarioIdAndEstadoIn(usuarioId, PRESTAMO_ABIERTO)) {
            if (!yaConMulta.contains(p.getId())) {
                total = total.add(MULTA_POR_DIA.multiply(BigDecimal.valueOf(diasRetraso(p))));
            }
        }
        return total;
    }

    public LectorVentanillaDto lectorDto(Usuario u) {
        String numero = u.getCodigoQr() != null ? u.getCodigoQr()
                : LectorService.numeroLector(u.getFechaRegistro(), u.getId());
        return new LectorVentanillaDto(u.getId(), nombre(u), iniciales(u), numero, u.getDni(), u.getEstado().name(),
                (int) prestamos.countByUsuarioIdAndEstadoIn(u.getId(), PRESTAMO_ABIERTO), deuda(u.getId()));
    }

    public EjemplarVentanillaDto ejemplarDto(Ejemplar e) {
        Libro l = e.getLibro();
        return new EjemplarVentanillaDto(e.getId(), e.getCodigoBarras(), l.getIsbn(), l.getTitulo(),
                CatalogoService.autores(l.getAutores()), CatalogoService.tono(l.getId()), l.getPaginas(),
                ubicacion(e), e.getEstado().name(), l.getPortadaUrl());
    }

    /** "Estante A-1 · Literatura" */
    public static String ubicacion(Ejemplar e) {
        return "Estante " + e.getUbicacion().getEstanteria() + " · " + e.getUbicacion().getSeccion();
    }

    public static String nombre(Usuario u) {
        return u.getNombres() + " " + u.getApellidos();
    }

    public static String iniciales(Usuario u) {
        return inicial(u.getNombres()) + inicial(u.getApellidos());
    }

    private static String inicial(String texto) {
        String t = texto.trim();
        return t.isEmpty() ? "" : t.substring(0, 1).toUpperCase(ES);
    }

    public static String limpio(String texto) {
        return texto == null ? "" : texto.trim();
    }

    /** Solo los dígitos (y la X final de algunos ISBN): así se compara un ISBN con o sin guiones. */
    public static String soloIsbn(String texto) {
        return limpio(texto).toUpperCase(ES).replaceAll("[^0-9X]", "");
    }

    public static String fecha(LocalDate fecha) {
        return fecha.format(DateTimeFormatter.ofPattern("d MMM yyyy", ES)).replace(".", "");
    }
}
