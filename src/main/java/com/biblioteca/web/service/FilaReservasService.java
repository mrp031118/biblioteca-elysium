package com.biblioteca.web.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.entity.Ejemplar;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.repository.EjemplarRepository;
import com.biblioteca.web.repository.ReservaRepository;

/**
 * La fila de espera de un libro. Está aparte porque la usan varios pasos:
 * el Lector (reservar y cancelar), la devolución en ventanilla (Paso 5) y el vencimiento de 24 h (Paso 6).
 *
 * Cómo se guarda la fila en la tabla reserva:
 *  - EN_COLA:    esperando. posicion = su puesto (1 = el siguiente).
 *  - DISPONIBLE: ya tiene una copia apartada y 24 h para recogerla (fecha_vence). posicion queda en 1.
 */
@Service
public class FilaReservasService {

    public static final int HORAS_PARA_RECOGER = 24;      // regla: 24 horas para recoger

    private final ReservaRepository reservas;
    private final EjemplarRepository ejemplares;

    public FilaReservasService(ReservaRepository reservas, EjemplarRepository ejemplares) {
        this.reservas = reservas;
        this.ejemplares = ejemplares;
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
        int libres = libres(libroId);
        if (libres == 0) {
            return 0;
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
        return atendidos;
    }
}
