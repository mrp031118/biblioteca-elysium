package com.biblioteca.web.service;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.ColaLibroDto;
import com.biblioteca.web.dto.ReservaVentanillaDto;
import com.biblioteca.web.dto.ResumenReservasDto;

/**
 * Reservas en ventanilla: la cola de cada libro y la entrega dentro de las 24 horas.
 *
 * POR AHORA USA DATOS DE PRUEBA EN MEMORIA. Más adelante cada método se reemplaza por consultas
 * a la base de datos (reserva, usuario, libro). Las operaciones serán transacciones (@Transactional).
 */
@Service
public class ReservaVentanillaService {

    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final int HORAS_RECOJO = 24;   // regla: 24 h para recoger

    /** Resultado de una operación: ok + el mensaje que se le muestra a la recepcionista. */
    public record Resultado(boolean ok, String mensaje) { }

    private record LibroMock(Long id, String titulo, String autor, String portada) { }

    private static class ReservaMock {
        final Long id;
        final LibroMock libro;
        final String lector;
        final String numero;
        final String dni;
        final LocalDateTime fecha;
        String estado;
        int posicion;
        LocalDateTime vence;

        ReservaMock(Long id, LibroMock libro, String lector, String numero, String dni,
                    LocalDateTime fecha, String estado, int posicion, LocalDateTime vence) {
            this.id = id;
            this.libro = libro;
            this.lector = lector;
            this.numero = numero;
            this.dni = dni;
            this.fecha = fecha;
            this.estado = estado;
            this.posicion = posicion;
            this.vence = vence;
        }
    }

    private final List<ReservaMock> reservas = new ArrayList<>();

    public ReservaVentanillaService() {
        LocalDateTime ahora = LocalDateTime.now();
        LibroMock ciudad = new LibroMock(3L, "La ciudad y los perros", "Mario Vargas Llosa", "ocre");
        LibroMock historia = new LibroMock(5L, "Historia de América Latina", "Tulio Halperín Donghi", "mostaza");
        LibroMock tunel = new LibroMock(4L, "El túnel", "Ernesto Sabato", "azul");
        LibroMock rayuela = new LibroMock(2L, "Rayuela", "Julio Cortázar", "arena");
        LibroMock cien = new LibroMock(1L, "Cien años de soledad", "Gabriel García Márquez", "teal");

        // Listas para entregar (DISPONIBLE): una a tiempo, una que vence en pocas horas y una vencida
        reservas.add(new ReservaMock(1L, ciudad, "Lucía Ramos", "BN-2024-03310", "72589631",
                ahora.minusDays(3), "DISPONIBLE", 1, ahora.plusHours(18)));
        reservas.add(new ReservaMock(2L, historia, "Jorge Ríos", "BN-2023-02210", "46012345",
                ahora.minusDays(2), "DISPONIBLE", 1, ahora.plusHours(3)));
        reservas.add(new ReservaMock(3L, tunel, "Marta Quispe", "BN-2022-05588", "70998877",
                ahora.minusDays(4), "DISPONIBLE", 1, ahora.minusHours(2)));

        // Colas de espera (EN_COLA)
        reservas.add(new ReservaMock(4L, rayuela, "Andrea Torres", "BN-2024-01177", "73456789",
                ahora.minusDays(5), "EN_COLA", 1, null));
        reservas.add(new ReservaMock(5L, rayuela, "Diego Paredes", "BN-2023-04419", "47123890",
                ahora.minusDays(3), "EN_COLA", 2, null));
        reservas.add(new ReservaMock(6L, rayuela, "Valeria Soto", "BN-2025-00233", "75321098",
                ahora.minusDays(1), "EN_COLA", 3, null));
        reservas.add(new ReservaMock(7L, cien, "Sofía Vega", "BN-2024-06101", "72001234",
                ahora.minusDays(2), "EN_COLA", 1, null));
        reservas.add(new ReservaMock(8L, ciudad, "Mateo Cruz", "BN-2025-00871", "76543210",
                ahora.minusDays(1), "EN_COLA", 2, null));
    }

    // ------------------------------------------------------------- consultas
    /**
     * Reservas listas para entregar, las que vencen primero arriba.
     * SELECT ... FROM reserva r JOIN usuario u ... JOIN libro l ...
     *  WHERE r.estado = 'DISPONIBLE' ORDER BY r.fecha_vence
     */
    public synchronized List<ReservaVentanillaDto> listas(String q) {
        LocalDateTime ahora = LocalDateTime.now();
        return reservas.stream()
                .filter(r -> "DISPONIBLE".equals(r.estado) && coincide(r, q))
                .sorted(Comparator.comparing(r -> r.vence))
                .map(r -> aDto(r, ahora))
                .toList();
    }

    /**
     * La cola de espera de cada libro, ordenada por posición.
     * SELECT ... FROM reserva WHERE estado = 'EN_COLA' ORDER BY libro_id, posicion
     */
    public synchronized List<ColaLibroDto> colas(String q) {
        LocalDateTime ahora = LocalDateTime.now();
        Map<Long, List<ReservaMock>> porLibro = new LinkedHashMap<>();
        reservas.stream()
                .filter(r -> "EN_COLA".equals(r.estado) && coincide(r, q))
                .sorted(Comparator.comparingInt((ReservaMock r) -> r.posicion))
                .forEach(r -> porLibro.computeIfAbsent(r.libro.id(), k -> new ArrayList<>()).add(r));

        List<ColaLibroDto> colas = new ArrayList<>();
        porLibro.forEach((libroId, lista) -> {
            LibroMock libro = lista.get(0).libro;
            colas.add(new ColaLibroDto(libroId, libro.titulo(), libro.autor(), libro.portada(),
                    lista.stream().map(r -> aDto(r, ahora)).toList()));
        });
        return colas;
    }

    public synchronized ResumenReservasDto resumen() {
        LocalDateTime ahora = LocalDateTime.now();
        int porRecoger = 0;
        int vencenHoy = 0;
        int vencidas = 0;
        int enCola = 0;
        for (ReservaMock r : reservas) {
            if ("EN_COLA".equals(r.estado)) {
                enCola++;
            } else if ("DISPONIBLE".equals(r.estado)) {
                if (r.vence.isBefore(ahora)) {
                    vencidas++;
                } else {
                    porRecoger++;
                    if (r.vence.toLocalDate().equals(LocalDate.now())) {
                        vencenHoy++;
                    }
                }
            }
        }
        return new ResumenReservasDto(porRecoger, vencenHoy, vencidas, enCola);
    }

    // ----------------------------------------------------------- operaciones
    /**
     * El lector no recogió el libro a tiempo: la reserva vencida se cancela y el ejemplar pasa al
     * siguiente de la cola, que tiene 24 horas más.
     * UPDATE reserva SET estado = 'CANCELADA' WHERE id = ?;
     * UPDATE reserva SET estado = 'DISPONIBLE', fecha_vence = NOW() + INTERVAL '24 hours', posicion = 1
     *  WHERE id = (primera EN_COLA del libro);  y a las demás: posicion = posicion - 1
     */
    public synchronized Resultado liberar(Long id) {
        ReservaMock r = buscar(id);
        if (r == null || !"DISPONIBLE".equals(r.estado)) {
            return new Resultado(false, "No encontramos esa reserva lista para entregar.");
        }
        if (!r.vence.isBefore(LocalDateTime.now())) {
            return new Resultado(false, "Esa reserva todavía está a tiempo: el lector aún puede recogerla.");
        }
        reservas.remove(r);

        ReservaMock siguiente = reservas.stream()
                .filter(x -> x.libro.id().equals(r.libro.id()) && "EN_COLA".equals(x.estado))
                .min(Comparator.comparingInt(x -> x.posicion))
                .orElse(null);
        if (siguiente == null) {
            return new Resultado(true, "Liberamos «" + r.libro.titulo() + "». No hay nadie en la cola: el ejemplar vuelve a su estante.");
        }
        reservas.stream()
                .filter(x -> x.libro.id().equals(r.libro.id()) && "EN_COLA".equals(x.estado))
                .forEach(x -> x.posicion--);
        siguiente.estado = "DISPONIBLE";
        siguiente.vence = LocalDateTime.now().plusHours(HORAS_RECOJO);
        return new Resultado(true, "Liberamos «" + r.libro.titulo() + "». Pasó a «" + siguiente.lector
                + "», que tiene 24 horas para recogerlo. Avísale.");
    }

    /**
     * Cancela una reserva en cola a pedido del lector y sube un puesto a los que esperan detrás.
     * UPDATE reserva SET estado = 'CANCELADA' WHERE id = ?;
     * UPDATE reserva SET posicion = posicion - 1 WHERE libro_id = ? AND estado = 'EN_COLA' AND posicion > ?
     */
    public synchronized Resultado cancelar(Long id) {
        ReservaMock r = buscar(id);
        if (r == null || !"EN_COLA".equals(r.estado)) {
            return new Resultado(false, "No encontramos esa reserva en cola.");
        }
        reservas.remove(r);
        reservas.stream()
                .filter(x -> x.libro.id().equals(r.libro.id()) && "EN_COLA".equals(x.estado) && x.posicion > r.posicion)
                .forEach(x -> x.posicion--);
        return new Resultado(true, "Cancelamos la reserva de «" + r.lector + "» para «" + r.libro.titulo() + "».");
    }

    // ------------------------------------------------------------ utilidades
    private ReservaMock buscar(Long id) {
        return reservas.stream().filter(r -> r.id.equals(id)).findFirst().orElse(null);
    }

    private ReservaVentanillaDto aDto(ReservaMock r, LocalDateTime ahora) {
        boolean vencida = r.vence != null && r.vence.isBefore(ahora);
        boolean venceHoy = r.vence != null && !vencida && r.vence.toLocalDate().equals(ahora.toLocalDate());
        return new ReservaVentanillaDto(r.id, r.libro.titulo(), r.libro.autor(), r.libro.portada(),
                r.lector, r.numero, r.dni, r.estado, r.posicion,
                formatoFecha(r.fecha), r.vence == null ? null : r.vence.toString(),
                r.vence == null ? null : formatoFechaHora(r.vence), vencida, venceHoy);
    }

    /** Busca por título, nombre del lector, N° de lector o DNI (sin distinguir mayúsculas ni tildes). */
    private boolean coincide(ReservaMock r, String q) {
        String texto = normalizar(q);
        if (texto.isBlank()) {
            return true;
        }
        return normalizar(r.libro.titulo() + " " + r.lector + " " + r.numero + " " + r.dni).contains(texto);
    }

    private static String normalizar(String texto) {
        String t = texto == null ? "" : texto;
        return Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(ES).trim();
    }

    private static String formatoFecha(LocalDateTime fecha) {
        return fecha.format(DateTimeFormatter.ofPattern("d MMM yyyy", ES)).replace(".", "");
    }

    private static String formatoFechaHora(LocalDateTime fecha) {
        return fecha.format(DateTimeFormatter.ofPattern("d MMM, HH:mm", ES)).replace(".", "");
    }
}