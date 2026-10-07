package com.biblioteca.web.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.entity.AsignacionTurno;
import com.biblioteca.web.entity.Turno;
import com.biblioteca.web.repository.AsignacionTurnoRepository;

/**
 * ¿La recepcionista está dentro de su turno AHORA?
 * Lee sus asignaciones (tabla asignacion_turno) y las horas de cada turno (tabla turno).
 * Lo usa TurnoInterceptor para cerrar la ventanilla fuera de horario.
 */
@Service
@Transactional(readOnly = true)
public class TurnoService {

    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] DIAS = { "lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo" };

    /**
     * enTurno:      si puede atender en este momento.
     * tieneTurnos:  si el administrador le asignó algún turno vigente.
     * proximoTexto: cuándo empieza su siguiente turno, por ejemplo "mañana, jueves, de 08:00 a 14:00" (null si no tiene).
     */
    public record Estado(boolean enTurno, boolean tieneTurnos, String proximoTexto) {
    }

    private final AsignacionTurnoRepository asignaciones;

    public TurnoService(AsignacionTurnoRepository asignaciones) {
        this.asignaciones = asignaciones;
    }

    public Estado estado(Long usuarioId) {
        LocalDate hoy = LocalDate.now();
        LocalTime ahora = LocalTime.now();
        List<AsignacionTurno> suyas = asignaciones.findConTurnoByUsuarioId(usuarioId);

        // ¿Alguno de sus turnos de HOY incluye esta hora?
        boolean enTurno = turnosDel(suyas, hoy).stream()
                .anyMatch(t -> !ahora.isBefore(t.getHoraInicio()) && ahora.isBefore(t.getHoraFin()));
        if (enTurno) {
            return new Estado(true, true, null);
        }

        // Su siguiente turno: lo que queda de hoy y, si no, los próximos 7 días
        for (int dias = 0; dias <= 7; dias++) {
            LocalDate fecha = hoy.plusDays(dias);
            for (Turno t : turnosDel(suyas, fecha)) {
                if (dias > 0 || t.getHoraInicio().isAfter(ahora)) {
                    String diaSemana = DIAS[fecha.getDayOfWeek().getValue() - 1];
                    String cuando = dias == 0 ? "hoy" : (dias == 1 ? "mañana, " + diaSemana : "el " + diaSemana);
                    return new Estado(false, true, cuando + ", de " + HORA.format(t.getHoraInicio())
                            + " a " + HORA.format(t.getHoraFin()));
                }
            }
        }
        return new Estado(false, false, null);
    }

    /** Los turnos que le tocan en esa fecha (según el día de la semana y la vigencia de la asignación), por hora. */
    private static List<Turno> turnosDel(List<AsignacionTurno> suyas, LocalDate fecha) {
        AsignacionTurno.Dia dia = AsignacionTurno.Dia.values()[fecha.getDayOfWeek().getValue() - 1];      // LUNES = 1
        return suyas.stream()
                .filter(a -> a.getDiaSemana() == dia)
                .filter(a -> !a.getFechaInicio().isAfter(fecha))
                .filter(a -> a.getFechaFin() == null || !a.getFechaFin().isBefore(fecha))
                .map(AsignacionTurno::getTurno)
                .sorted(Comparator.comparing(Turno::getHoraInicio))
                .toList();
    }

    /** "miércoles 7 de octubre, 21:40" (para mostrar la hora actual en la página de aviso). */
    public String ahoraTexto() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM, HH:mm", ES));
    }
}
