package com.biblioteca.web.tareas;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * El "reloj" del sistema: decide CADA CUÁNTO se aplican las reglas automáticas.
 *
 *  - Reservas vencidas: cada 5 minutos (un lector no debería retener una copia mucho más de sus 24 h).
 *  - Préstamos vencidos y bloqueos: cada hora. Son reglas por día, pero se repasan cada hora (y al arrancar)
 *    para que también se apliquen si la aplicación estuvo apagada a la medianoche.
 *
 * Los tiempos se pueden cambiar en application.properties (en milisegundos):
 *    app.tareas.reservas-ms=300000
 *    app.tareas.prestamos-ms=3600000
 *
 * Si una tarea falla, se anota el error y se vuelve a intentar en la siguiente vuelta: nunca detiene la aplicación.
 */
@Component
public class TareasProgramadas {

    private static final Logger log = LoggerFactory.getLogger(TareasProgramadas.class);

    private final ReglasAutomaticasService reglas;

    public TareasProgramadas(ReglasAutomaticasService reglas) {
        this.reglas = reglas;
    }

    @Scheduled(initialDelayString = "${app.tareas.inicio-ms:20000}", fixedDelayString = "${app.tareas.reservas-ms:300000}")
    public void reservasVencidas() {
        try {
            int canceladas = reglas.vencerReservas();
            if (canceladas > 0) {
                log.info(">>> TAREA: {} reserva(s) vencida(s) cancelada(s); la copia pasó al siguiente de la fila", canceladas);
            }
        } catch (RuntimeException e) {
            log.error(">>> TAREA reservasVencidas falló; se reintentará en la siguiente vuelta", e);
        }
    }

    @Scheduled(initialDelayString = "${app.tareas.inicio-ms:20000}", fixedDelayString = "${app.tareas.prestamos-ms:3600000}")
    public void prestamosVencidosYBloqueos() {
        try {
            int vencidos = reglas.marcarPrestamosVencidos();
            int bloqueados = reglas.bloquearPorRetraso();
            if (vencidos > 0 || bloqueados > 0) {
                log.info(">>> TAREA: {} préstamo(s) pasaron a VENCIDO; {} cuenta(s) bloqueada(s) por 3 días de retraso",
                        vencidos, bloqueados);
            }
        } catch (RuntimeException e) {
            log.error(">>> TAREA prestamosVencidosYBloqueos falló; se reintentará en la siguiente vuelta", e);
        }
    }
}
