package com.biblioteca.web.tareas;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.entity.Prestamo;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.ReservaRepository;
import com.biblioteca.web.repository.UsuarioRepository;
import com.biblioteca.web.service.FilaReservasService;

/**
 * Las reglas que el sistema aplica SOLO, sin que nadie apriete un botón (documento, sección 4.3):
 *  - cancelar las reservas que nadie recogió en 24 horas y pasar la copia al siguiente de la fila;
 *  - marcar como VENCIDO el préstamo cuya fecha límite ya pasó;
 *  - bloquear la cuenta a los 3 días de retraso (el segundo bloqueo es permanente).
 *
 * Aquí está la lógica, cada método en su transacción. Cuándo se ejecutan lo decide TareasProgramadas.
 * No usa "el usuario de la sesión": estas tareas corren sin que nadie haya iniciado sesión.
 */
@Service
public class ReglasAutomaticasService {

    public static final int DIAS_BLOQUEO = 3;             // regla: bloqueo a los 3 días de retraso
    private static final List<Prestamo.Estado> ABIERTO = List.of(Prestamo.Estado.ACTIVO, Prestamo.Estado.VENCIDO);

    private final ReservaRepository reservas;
    private final PrestamoRepository prestamos;
    private final UsuarioRepository usuarios;
    private final FilaReservasService fila;

    public ReglasAutomaticasService(ReservaRepository reservas, PrestamoRepository prestamos,
                                    UsuarioRepository usuarios, FilaReservasService fila) {
        this.reservas = reservas;
        this.prestamos = prestamos;
        this.usuarios = usuarios;
        this.fila = fila;
    }

    /**
     * Reservas DISPONIBLE cuyo plazo de 24 h ya pasó: se cancelan y la copia pasa al siguiente de la fila.
     * Devuelve cuántas se cancelaron.
     */
    @Transactional
    public int vencerReservas() {
        List<Reserva> vencidas = new ArrayList<>(
                reservas.findByEstadoAndFechaVenceBefore(Reserva.Estado.DISPONIBLE, LocalDateTime.now()));
        // Siempre en el mismo orden (por libro): así dos procesos nunca se quedan esperándose uno al otro
        vencidas.sort(Comparator.comparing((Reserva r) -> r.getLibro().getId()).thenComparing(Reserva::getId));
        int canceladas = 0;
        for (Reserva r : vencidas) {
            if (fila.cancelar(r).hecho()) {
                canceladas++;
            }
        }
        return canceladas;
    }

    /** Préstamos ACTIVO con la fecha límite pasada: quedan VENCIDO. Devuelve cuántos cambió. */
    @Transactional
    public int marcarPrestamosVencidos() {
        return prestamos.marcarVencidos(LocalDate.now());
    }

    /**
     * Lectores ACTIVO que retienen un libro con 3 días de retraso o más: su cuenta pasa a BLOQUEADO
     * (o a BLOQUEADO_PERMANENTE si ya habían tenido un bloqueo) y se suma 1 a veces_bloqueado.
     * Devuelve cuántas cuentas bloqueó.
     */
    @Transactional
    public int bloquearPorRetraso() {
        LocalDate limite = LocalDate.now().minusDays(DIAS_BLOQUEO);          // fecha límite hasta ese día = 3 días o más
        TreeSet<Long> lectores = new TreeSet<>();                            // ordenados y sin repetir
        for (Prestamo p : prestamos.findByEstadoInAndFechaLimiteLessThanEqual(ABIERTO, limite)) {
            lectores.add(p.getUsuario().getId());
        }

        int bloqueados = 0;
        for (Long id : lectores) {
            // Se toma al lector y se lee su estado en ese momento (por si la ventanilla lo está atendiendo ahora)
            Usuario u = usuarios.bloquearPorId(id).orElse(null);
            if (u != null && u.getEstado() == Usuario.Estado.ACTIVO) {
                u.setEstado(u.getVecesBloqueado() >= 1 ? Usuario.Estado.BLOQUEADO_PERMANENTE : Usuario.Estado.BLOQUEADO);
                u.setVecesBloqueado(u.getVecesBloqueado() + 1);
                bloqueados++;
            }
        }
        return bloqueados;
    }
}
