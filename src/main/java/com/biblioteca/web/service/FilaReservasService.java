package com.biblioteca.web.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.entity.Ejemplar;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.repository.EjemplarRepository;
import com.biblioteca.web.repository.LibroRepository;
import com.biblioteca.web.repository.ReservaRepository;

/**
 * La fila de espera de un libro. Está aparte porque la usan varios pasos:
 * el Lector (reservar y cancelar), la ventanilla (devolver, liberar y cancelar) y el vencimiento de 24 h.
 *
 * Cómo se guarda la fila en la tabla reserva:
 *  - EN_COLA:    esperando. posicion = su puesto (1 = el siguiente).
 *  - DISPONIBLE: ya tiene una copia apartada y 24 h para recogerla (fecha_vence). posicion queda en 1.
 */
@Service
public class FilaReservasService {

    public static final int HORAS_PARA_RECOGER = 24;      // regla: 24 horas para recoger
    private static final List<Reserva.Estado> EN_CURSO = List.of(Reserva.Estado.EN_COLA, Reserva.Estado.DISPONIBLE);

    private final ReservaRepository reservas;
    private final EjemplarRepository ejemplares;
    private final LibroRepository libros;

    public FilaReservasService(ReservaRepository reservas, EjemplarRepository ejemplares, LibroRepository libros) {
        this.reservas = reservas;
        this.ejemplares = ejemplares;
        this.libros = libros;
    }

    /**
     * Copias que se pueden ofrecer ahora mismo:
     * ejemplares DISPONIBLE menos los que ya están apartados para una reserva DISPONIBLE.
     */
    @Transactional(readOnly = true)
    public int libres(Long libroId) {
        long enEstante = ejemplares.countByLibroIdAndEstado(libroId, Ejemplar.Estado.DISPONIBLE);
        long apartados = reservas.countByLibroIdAndEstado(libroId, Reserva.Estado.DISPONIBLE);
        return (int) Math.max(0, enEstante - apartados);
    }

    /** Cuántas personas esperan ese libro. */
    @Transactional(readOnly = true)
    public int enCola(Long libroId) {
        return (int) reservas.countByLibroIdAndEstado(libroId, Reserva.Estado.EN_COLA);
    }

    /** Fecha y hora límite para recoger un libro que se aparta ahora. */
    public static LocalDateTime venceDesdeAhora() {
        return LocalDateTime.now().plusHours(HORAS_PARA_RECOGER).truncatedTo(ChronoUnit.SECONDS);
    }

    /**
     * Mientras haya copias libres, el primero de la fila pasa a DISPONIBLE (con sus 24 h)
     * y los demás suben un puesto. Se llama después de cancelar, devolver o vencer una reserva.
     * Devuelve a cuántos lectores les tocó el libro.
     */
    @Transactional
    public int avanzar(Long libroId) {
        return avanzarYListar(libroId).size();
    }

    /** Igual que avanzar(), pero devuelve las reservas que pasaron a DISPONIBLE (para avisar a esos lectores). */
    @Transactional
    public List<Reserva> avanzarYListar(Long libroId) {
        int libres = libres(libroId);
        if (libres == 0) {
            return List.of();
        }
        List<Reserva> fila = reservas.findByLibroIdAndEstadoOrderByPosicionAsc(libroId, Reserva.Estado.EN_COLA);
        int atendidos = Math.min(libres, fila.size());
        for (int i = 0; i < fila.size(); i++) {
            Reserva r = fila.get(i);
            if (i < atendidos) {
                r.setEstado(Reserva.Estado.DISPONIBLE);
                r.setFechaVence(venceDesdeAhora());
                r.setPosicion(1);
            } else {
                r.setPosicion(i - atendidos + 1);       // los que siguen esperando: puestos 1, 2, 3...
            }
        }
        return List.copyOf(fila.subList(0, atendidos));
    }

    /** Lo que pasó al cerrar una reserva: si se cerró y a quiénes les tocó el libro después. */
    public record Cierre(boolean hecho, List<Reserva> lesToco) {
    }

    /**
     * Cancela una reserva en curso (a pedido del lector, o porque venció su plazo de 24 h),
     * reacomoda la fila y, si quedó una copia libre, se la aparta al siguiente.
     *
     * Primero toma el libro (nadie más mueve su fila mientras tanto) y recién ahí confirma en la base
     * que la reserva sigue en curso: si justo la acaban de entregar en ventanilla, no la toca.
     */
    @Transactional
    public Cierre cancelar(Reserva r) {
        Long libroId = r.getLibro().getId();
        libros.bloquearPorId(libroId);
        if (!reservas.existsByIdAndEstadoIn(r.getId(), EN_CURSO)) {
            return new Cierre(false, List.of());
        }

        r.setEstado(Reserva.Estado.CANCELADA);
        r.setFechaVence(null);
        reservas.flush();                                 // que las consultas siguientes ya la vean cancelada

        List<Reserva> enCola = reservas.findByLibroIdAndEstadoOrderByPosicionAsc(libroId, Reserva.Estado.EN_COLA);
        for (int i = 0; i < enCola.size(); i++) {
            enCola.get(i).setPosicion(i + 1);             // los que esperan quedan en los puestos 1, 2, 3...
        }
        return new Cierre(true, avanzarYListar(libroId));
    }
}
