package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.AvisoVentanillaDto;
import com.biblioteca.web.dto.MovimientoDto;
import com.biblioteca.web.dto.RecepcionistaDto;
import com.biblioteca.web.dto.ResumenVentanillaDto;

/**
 * Datos de la recepcionista.
 * POR AHORA SON DATOS DE PRUEBA: más adelante cada método se reemplaza por
 * consultas a la base de datos (prestamo, reserva, multa, ejemplar,
 * asignacion_turno).
 */
@Service
public class RecepcionService {

    private static final Locale ES = Locale.forLanguageTag("es-PE");

    // ------------------------------------------------------- recepcionista
    public RecepcionistaDto obtenerRecepcionista() {
        // Turno de hoy: saldrá de asignacion_turno + turno
        LocalTime inicio = LocalTime.of(8, 0);
        LocalTime fin = LocalTime.of(14, 0);
        LocalTime ahora = LocalTime.now();
        boolean enTurno = !ahora.isBefore(inicio) && ahora.isBefore(fin);

        return new RecepcionistaDto(
                "Ana Castillo",
                "Ana",
                "AC",
                List.of("Recepcionista"), // roles del usuario (usuario_rol)
                "Mañana",
                fin.format(DateTimeFormatter.ofPattern("HH:mm")),
                enTurno);
    }

    // --------------------------------------------------------------- resumen
    public ResumenVentanillaDto resumen() {
        return new ResumenVentanillaDto(
                24, // prestamo con fecha_prestamo = hoy
                18, // prestamo con fecha_prestamo = ayer
                18, // prestamo con fecha_devolucion = hoy
                8, // prestamos ACTIVOS con fecha_limite = hoy
                7, // reserva en estado DISPONIBLE
                3, // ... cuya fecha_vence es hoy
                5, // multa PENDIENTE
                new BigDecimal("48.00"), // suma de esas multas
                8452, // ejemplar DISPONIBLE
                9120); // total de ejemplares
    }

    // ------------------------------------------------- actividad y avisos
    public List<MovimientoDto> movimientos() {
        String yo = "Ana Castillo";
        return List.of(
                new MovimientoDto("PRESTAMO", "Préstamo registrado", "Cien años de soledad · María González",
                        "Hace 12 min", yo),
                new MovimientoDto("DEVOLUCION", "Devolución completada", "Rayuela · Carlos Méndez", "Hace 34 min", yo),
                new MovimientoDto("EJEMPLAR", "Ejemplar añadido", "Historia de América Latina", "Hace 1 h", yo),
                new MovimientoDto("MULTA", "Multa cobrada", "S/ 8.00 · Pedro Salas", "Hace 2 h", yo));
    }

    public List<AvisoVentanillaDto> avisos() {
        return List.of(
                new AvisoVentanillaDto("RESERVA", "Reserva pendiente de recojo",
                        "«La ciudad y los perros» ya está disponible para el siguiente lector en cola.",
                        "Gestionar reserva", "/recepcion/reservas"),
                new AvisoVentanillaDto("BLOQUEO", "2 lectores llegan hoy a 3 días de retraso",
                        "Sus cuentas se bloquearán si no devuelven sus libros.",
                        "Ver préstamos vencidos", "/recepcion/prestamos"),
                new AvisoVentanillaDto("MULTAS", "5 multas por cobrar",
                        "Suman S/ 48.00 entre todos los lectores.",
                        "Cobrar multas", "/recepcion/multas"),
                new AvisoVentanillaDto("DEVOLUCIONES", "3 devoluciones próximas",
                        "Préstamos con fecha de devolución en las próximas 48 horas.",
                        null, null));
    }

    // --------------------------------------------------------------- textos
    public String saludo() {
        int hora = LocalTime.now().getHour();
        return hora < 12 ? "Buen día" : (hora < 19 ? "Buenas tardes" : "Buenas noches");
    }

    public String hoyTexto() {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", ES));
    }
}