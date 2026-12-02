package com.biblioteca.web.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.biblioteca.web.entity.AsignacionTurno;
import com.biblioteca.web.entity.Turno;

/**
 * Textos y reglas pequeñas que comparten Personal, Turnos y Reportes del Administrador:
 * cómo se llama un turno en pantalla, cómo se resumen los días ("Lun a Vie") y si una asignación está vigente.
 */
public final class EquipoApoyo {

    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] CORTOS = { "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom" };
    private static final String[] LARGOS = { "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo" };

    private EquipoApoyo() {
    }

    /** En la base el turno se llama MANANA o TARDE; en pantalla, "Mañana" o "Tarde". */
    public static String nombreTurno(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return "";
        }
        String n = nombre.trim();
        if ("MANANA".equalsIgnoreCase(n) || "MAÑANA".equalsIgnoreCase(n)) {
            return "Mañana";
        }
        return n.substring(0, 1).toUpperCase(ES) + n.substring(1).toLowerCase(ES);
    }

    /** "08:00 – 14:00" */
    public static String horario(Turno t) {
        return HORA.format(t.getHoraInicio()) + " – " + HORA.format(t.getHoraFin());
    }

    public static String hora(LocalTime t) {
        return HORA.format(t);
    }

    /** "Lun", "Mar"... para la cabecera de la tabla de horarios. */
    public static String diaCorto(AsignacionTurno.Dia d) {
        return CORTOS[d.ordinal()];
    }

    public static String diaLargo(AsignacionTurno.Dia d) {
        return LARGOS[d.ordinal()];
    }

    /** ¿La asignación vale hoy o más adelante? (las que ya terminaron quedan solo como historial) */
    public static boolean vigente(AsignacionTurno a, LocalDate hoy) {
        return a.getFechaFin() == null || !a.getFechaFin().isBefore(hoy);
    }

    /**
     * Resume los días: {LUNES..VIERNES} -> "Lun a Vie", {SABADO, DOMINGO} -> "Sáb y Dom", {LUNES, MIERCOLES} -> "Lun, Mié".
     * Sin días: "Sin horario".
     */
    public static String diasTexto(Collection<AsignacionTurno.Dia> dias) {
        Set<AsignacionTurno.Dia> set = dias.isEmpty() ? EnumSet.noneOf(AsignacionTurno.Dia.class) : EnumSet.copyOf(dias);
        if (set.isEmpty()) {
            return "Sin horario";
        }
        if (set.size() == 7) {
            return "Todos los días";
        }
        List<AsignacionTurno.Dia> orden = new ArrayList<>(set);
        int primero = orden.get(0).ordinal();
        int ultimo = orden.get(orden.size() - 1).ordinal();
        boolean seguidos = ultimo - primero + 1 == orden.size();
        if (orden.size() == 1) {
            return CORTOS[primero];
        }
        if (orden.size() == 2) {
            return CORTOS[primero] + " y " + CORTOS[ultimo];
        }
        if (seguidos) {
            return CORTOS[primero] + " a " + CORTOS[ultimo];
        }
        List<String> partes = new ArrayList<>();
        orden.forEach(d -> partes.add(CORTOS[d.ordinal()]));
        return String.join(", ", partes);
    }

    /** ¿Esa hora cae dentro del turno? (inicio incluido, fin excluido, igual que TurnoService) */
    public static boolean dentro(Turno t, LocalTime hora) {
        return !hora.isBefore(t.getHoraInicio()) && hora.isBefore(t.getHoraFin());
    }
}
