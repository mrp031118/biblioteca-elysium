package com.biblioteca.web.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.ColaLibroDto;
import com.biblioteca.web.dto.ReservaVentanillaDto;
import com.biblioteca.web.dto.ResumenReservasDto;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.ReservaRepository;

/**
 * Reservas en ventanilla, con datos reales: los libros apartados que esperan a su lector (24 h)
 * y la fila de espera de cada título. Las reglas de la fila están en FilaReservasService.
 */
@Service
@Transactional(readOnly = true)
public class ReservaVentanillaService {

    private static final Locale ES = Locale.forLanguageTag("es-PE");

    /** Resultado de una operación: ok + el mensaje que se le muestra a la recepcionista. */
    public record Resultado(boolean ok, String mensaje) { }

    private final ReservaRepository reservas;
    private final FilaReservasService fila;

    public ReservaVentanillaService(ReservaRepository reservas, FilaReservasService fila) {
        this.reservas = reservas;
        this.fila = fila;
    }

    // ------------------------------------------------------------- consultas
    /** Reservas listas para entregar (DISPONIBLE), las que vencen primero arriba. */
    public List<ReservaVentanillaDto> listas(String q) {
        LocalDateTime ahora = LocalDateTime.now();
        return reservas.findConTodoByEstado(Reserva.Estado.DISPONIBLE).stream()
                .filter(r -> coincide(r, q))
                .sorted(Comparator.comparing(Reserva::getFechaVence, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(r -> aDto(r, ahora))
                .toList();
    }

    /** La fila de espera (EN_COLA) de cada libro, ordenada por puesto. Primero el libro con más gente esperando. */
    public List<ColaLibroDto> colas(String q) {
        LocalDateTime ahora = LocalDateTime.now();
        Map<Long, List<Reserva>> porLibro = new LinkedHashMap<>();
        reservas.findConTodoByEstado(Reserva.Estado.EN_COLA).stream()
                .filter(r -> coincide(r, q))
                .sorted(Comparator.comparingInt(Reserva::getPosicion))
                .forEach(r -> porLibro.computeIfAbsent(r.getLibro().getId(), k -> new ArrayList<>()).add(r));

        List<ColaLibroDto> colas = new ArrayList<>();
        for (List<Reserva> lista : porLibro.values()) {
            Reserva primera = lista.get(0);
            colas.add(new ColaLibroDto(primera.getLibro().getId(), primera.getLibro().getTitulo(),
                    CatalogoService.autores(primera.getLibro().getAutores()),
                    CatalogoService.tono(primera.getLibro().getId()),
                    lista.stream().map(r -> aDto(r, ahora)).toList(), primera.getLibro().getPortadaUrl()));
        }
        colas.sort(Comparator.comparingInt((ColaLibroDto c) -> c.reservas().size()).reversed()
                .thenComparing(ColaLibroDto::titulo));
        return colas;
    }

    public ResumenReservasDto resumen() {
        LocalDateTime ahora = LocalDateTime.now();
        int porRecoger = 0;
        int vencenHoy = 0;
        int vencidas = 0;
        for (Reserva r : reservas.findConTodoByEstado(Reserva.Estado.DISPONIBLE)) {
            if (vencida(r, ahora)) {
                vencidas++;
            } else {
                porRecoger++;
                if (r.getFechaVence() != null && r.getFechaVence().toLocalDate().equals(LocalDate.now())) {
                    vencenHoy++;
                }
            }
        }
        return new ResumenReservasDto(porRecoger, vencenHoy, vencidas, (int) reservas.countByEstado(Reserva.Estado.EN_COLA));
    }

    // ----------------------------------------------------------- operaciones
    /**
     * El lector no recogió el libro a tiempo: la reserva vencida se cancela y la copia pasa al siguiente
     * de la fila, que tiene 24 horas más. (La tarea programada hace esto mismo sola cada pocos minutos;
     * el botón sirve para no esperar.)
     */
    @Transactional
    public Resultado liberar(Long id) {
        Reserva r = reservas.findById(id).orElse(null);
        if (r == null || r.getEstado() != Reserva.Estado.DISPONIBLE) {
            return new Resultado(false, "No encontramos esa reserva lista para entregar.");
        }
        if (!vencida(r, LocalDateTime.now())) {
            return new Resultado(false, "Esa reserva todavía está a tiempo: el lector aún puede recogerla.");
        }
        String titulo = r.getLibro().getTitulo();
        FilaReservasService.Cierre cierre = fila.cancelar(r);
        if (!cierre.hecho()) {
            return new Resultado(false, "Esa reserva ya no está pendiente (quizá se acaba de entregar o liberar).");
        }
        if (cierre.lesToco().isEmpty()) {
            return new Resultado(true, "Liberamos «" + titulo + "». No hay nadie en la cola: el ejemplar vuelve a su estante.");
        }
        return new Resultado(true, "Liberamos «" + titulo + "». Pasó a «" + nombre(cierre.lesToco().get(0).getUsuario())
                + "», que tiene 24 horas para recogerlo. Avísale.");
    }

    /** Cancela una reserva en cola a pedido del lector y sube un puesto a los que esperan detrás. */
    @Transactional
    public Resultado cancelar(Long id) {
        Reserva r = reservas.findById(id).orElse(null);
        if (r == null || r.getEstado() != Reserva.Estado.EN_COLA) {
            return new Resultado(false, "No encontramos esa reserva en cola.");
        }
        String lector = nombre(r.getUsuario());
        String titulo = r.getLibro().getTitulo();
        if (!fila.cancelar(r).hecho()) {
            return new Resultado(false, "Esa reserva ya no está en cola.");
        }
        return new Resultado(true, "Cancelamos la reserva de «" + lector + "» para «" + titulo + "».");
    }

    // ------------------------------------------------------------ utilidades
    private static boolean vencida(Reserva r, LocalDateTime ahora) {
        return r.getFechaVence() != null && r.getFechaVence().isBefore(ahora);
    }

    private ReservaVentanillaDto aDto(Reserva r, LocalDateTime ahora) {
        LocalDateTime vence = r.getFechaVence();
        boolean vencida = vencida(r, ahora);
        boolean venceHoy = vence != null && !vencida && vence.toLocalDate().equals(ahora.toLocalDate());
        Usuario u = r.getUsuario();
        return new ReservaVentanillaDto(r.getId(), r.getLibro().getTitulo(),
                CatalogoService.autores(r.getLibro().getAutores()), CatalogoService.tono(r.getLibro().getId()),
                nombre(u), numero(u), u.getDni(), r.getEstado().name(), r.getPosicion(),
                formatoFecha(r.getFechaReserva()),
                vence == null ? null : vence.truncatedTo(ChronoUnit.SECONDS).toString(),
                vence == null ? null : formatoFechaHora(vence), vencida, venceHoy,
                r.getLibro().getPortadaUrl());
    }

    /** Busca por título, nombre del lector, N° de lector o DNI (sin distinguir mayúsculas ni tildes). */
    private static boolean coincide(Reserva r, String q) {
        String texto = CatalogoService.normalizar(q);
        if (texto.isBlank()) {
            return true;
        }
        Usuario u = r.getUsuario();
        return CatalogoService.normalizar(r.getLibro().getTitulo() + " " + nombre(u) + " " + numero(u) + " " + u.getDni())
                .contains(texto);
    }

    private static String nombre(Usuario u) {
        return VentanillaApoyo.nombre(u);
    }

    private static String numero(Usuario u) {
        return u.getCodigoQr() != null ? u.getCodigoQr() : LectorService.numeroLector(u.getFechaRegistro(), u.getId());
    }

    private static String formatoFecha(LocalDateTime fecha) {
        return fecha.format(DateTimeFormatter.ofPattern("d MMM yyyy", ES)).replace(".", "");
    }

    private static String formatoFechaHora(LocalDateTime fecha) {
        return fecha.format(DateTimeFormatter.ofPattern("d MMM, HH:mm", ES)).replace(".", "");
    }
}
