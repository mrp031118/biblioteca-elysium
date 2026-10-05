package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.ControlDto;
import com.biblioteca.web.dto.EjemplarVentanillaDto;
import com.biblioteca.web.dto.LectorVentanillaDto;
import com.biblioteca.web.dto.PrestamoRegistradoDto;
import com.biblioteca.web.dto.VerificacionPrestamoDto;

/**
 * Registro de préstamos en ventanilla.
 *
 * POR AHORA USA DATOS DE PRUEBA EN MEMORIA. Más adelante cada búsqueda se reemplaza por
 * consultas a la base de datos, y registrar() se convierte en UNA transacción (@Transactional) que:
 *   1. inserta el préstamo (entregado_por = recepcionista logueada, fecha_limite, creado_en)
 *   2. cambia el ejemplar a PRESTADO
 *   3. si el lector tenía una reserva DISPONIBLE de ese título, la pasa a COMPLETADA
 */
@Service
public class PrestamoVentanillaService {

    private static final int MAX_PRESTAMOS = LectorService.MAX_PRESTAMOS;   // regla: máx. 3
    private static final Locale ES = Locale.forLanguageTag("es-PE");

    // ------------------------------------------------ datos de prueba
    private record LibroMock(Long id, String isbn, String titulo, String autor, String portada, int paginas) { }

    private record EjemplarMock(Long id, String codigo, LibroMock libro, String ubicacion, String estado) { }

    private record LectorMock(Long id, String nombre, String iniciales, String numero, String dni,
                              String estado, BigDecimal multas, Set<Long> librosPrestados) { }

    private record ReservaMock(Long lectorId, Long libroId, String estado) { }

    private static final LibroMock CIEN = new LibroMock(1L, "9788437604947", "Cien años de soledad", "Gabriel García Márquez", "teal", 471);
    private static final LibroMock RAYUELA = new LibroMock(2L, "9788437604954", "Rayuela", "Julio Cortázar", "arena", 600);
    private static final LibroMock CIUDAD = new LibroMock(3L, "9788466379717", "La ciudad y los perros", "Mario Vargas Llosa", "ocre", 410);
    private static final LibroMock TUNEL = new LibroMock(4L, "9789500722469", "El túnel", "Ernesto Sabato", "azul", 160);
    private static final LibroMock HISTORIA = new LibroMock(5L, "9789505573417", "Historia de América Latina", "Tulio Halperín Donghi", "mostaza", 650);

    private static final List<EjemplarMock> EJEMPLARES = List.of(
            new EjemplarMock(101L, "BIB-000101", CIEN, "Estante A-2 · Literatura", "DISPONIBLE"),
            new EjemplarMock(102L, "BIB-000102", CIEN, "Estante A-2 · Literatura", "PRESTADO"),
            new EjemplarMock(201L, "BIB-000201", RAYUELA, "Estante A-1 · Literatura", "DISPONIBLE"),
            new EjemplarMock(301L, "BIB-000301", CIUDAD, "Estante A-2 · Literatura", "DISPONIBLE"),
            new EjemplarMock(401L, "BIB-000401", TUNEL, "Estante A-1 · Literatura", "DISPONIBLE"),
            new EjemplarMock(501L, "BIB-000501", HISTORIA, "Estante C-1 · Historia", "DANADO"),
            new EjemplarMock(502L, "BIB-000502", HISTORIA, "Estante C-1 · Historia", "DISPONIBLE"));

    private static final List<LectorMock> LECTORES = List.of(
            new LectorMock(1L, "María González", "MG", "BN-2022-08471", "70123456", "ACTIVO", BigDecimal.ZERO, Set.of(1L, 2L)),
            new LectorMock(2L, "Carlos Méndez", "CM", "BN-2023-01532", "71234567", "ACTIVO", BigDecimal.ZERO, Set.of(3L, 4L, 5L)),
            new LectorMock(3L, "Pedro Salas", "PS", "BN-2021-00977", "45879632", "BLOQUEADO", new BigDecimal("12.00"), Set.of()),
            new LectorMock(4L, "Lucía Ramos", "LR", "BN-2024-03310", "72589631", "ACTIVO", new BigDecimal("8.00"), Set.of()));

    // Lucía tiene "La ciudad y los perros" reservado y ya disponible para recoger
    private static final List<ReservaMock> RESERVAS = List.of(new ReservaMock(4L, 3L, "DISPONIBLE"));

    // ------------------------------------------------- verificar
    public VerificacionPrestamoDto verificar(String textoLector, String textoEjemplar) {
        LectorMock lector = buscarLector(textoLector);
        EjemplarMock ejemplar = buscarEjemplar(textoEjemplar);

        List<ControlDto> controles = new ArrayList<>();
        if (lector == null) {
            controles.add(ControlDto.error("No encontramos ningún lector con «" + limpio(textoLector) + "». Revisa el número de lector o el DNI."));
        }
        if (ejemplar == null) {
            controles.add(ControlDto.error("No encontramos ningún ejemplar con «" + limpio(textoEjemplar) + "». Revisa el código de barras o el ISBN."));
        }
        if (lector == null || ejemplar == null) {
            return armar(lector, ejemplar, controles, 0, "", false);
        }

        // 1. Estado de la cuenta
        switch (lector.estado()) {
            case "ACTIVO" -> controles.add(ControlDto.ok("La cuenta del lector está activa."));
            case "BLOQUEADO" -> controles.add(ControlDto.error("La cuenta está bloqueada por retraso. Debe devolver sus libros y pagar sus multas."));
            case "BLOQUEADO_PERMANENTE" -> controles.add(ControlDto.error("La cuenta tiene un bloqueo permanente. Solo el administrador puede revisarlo."));
            default -> controles.add(ControlDto.error("La cuenta del lector está inactiva."));
        }

        // 2. Máximo 3 libros físicos
        int activos = lector.librosPrestados().size();
        if (activos >= MAX_PRESTAMOS) {
            controles.add(ControlDto.error("Ya tiene " + activos + " libros prestados (el máximo es " + MAX_PRESTAMOS + ")."));
        } else {
            controles.add(ControlDto.ok("Cupo disponible: " + activos + " de " + MAX_PRESTAMOS + " libros prestados."));
        }

        // 3. No repetir el mismo título
        if (lector.librosPrestados().contains(ejemplar.libro().id())) {
            controles.add(ControlDto.error("Ya tiene prestado «" + ejemplar.libro().titulo() + "» (no se presta el mismo título dos veces)."));
        } else {
            controles.add(ControlDto.ok("No repite ningún título que ya tenga prestado."));
        }

        // 4. Estado del ejemplar
        switch (ejemplar.estado()) {
            case "DISPONIBLE" -> controles.add(ControlDto.ok("El ejemplar está disponible."));
            case "PRESTADO" -> controles.add(ControlDto.error("El ejemplar ya está prestado a otro lector."));
            default -> controles.add(ControlDto.error("El ejemplar está dañado y no se puede prestar."));
        }

        // 5. Reservas de ese título
        boolean completaReserva = false;
        boolean reservadoParaOtro = false;
        for (ReservaMock r : RESERVAS) {
            if (!r.libroId().equals(ejemplar.libro().id())) continue;
            if (r.lectorId().equals(lector.id())) {
                if ("DISPONIBLE".equals(r.estado())) {
                    completaReserva = true;
                    controles.add(ControlDto.ok("Tenía este título reservado: el préstamo completa su reserva."));
                } else {
                    controles.add(ControlDto.error("Tiene este título en la cola de espera. Debe esperar a que le avisen."));
                }
            } else if ("DISPONIBLE".equals(r.estado())) {
                reservadoParaOtro = true;
                controles.add(ControlDto.error("Este ejemplar está reservado para otro lector (tiene 24 horas para recogerlo)."));
            }
        }
        if (!completaReserva && !reservadoParaOtro && controles.stream().noneMatch(c -> c.texto().contains("cola de espera"))) {
            controles.add(ControlDto.ok("No hay reservas de otros lectores sobre este título."));
        }

        // 6. Avisos (no impiden el préstamo)
        if (lector.multas().signum() > 0) {
            controles.add(ControlDto.aviso("Tiene multas pendientes por S/ " + lector.multas().toPlainString()
                    + ". Recuérdale que debe pagarlas en ventanilla."));
        }

        // 7. Plazo según las páginas
        int plazo = plazoDias(ejemplar.libro().paginas());
        String fechaLimite = formato(LocalDate.now().plusDays(plazo));

        return armar(lector, ejemplar, controles, plazo, fechaLimite, completaReserva);
    }

    // ------------------------------------------------- registrar
    /** Vuelve a verificar (nunca se confía solo en lo que mostró la pantalla) y registra si todo está bien. */
    public Optional<PrestamoRegistradoDto> registrar(String textoLector, String textoEjemplar) {
        VerificacionPrestamoDto v = verificar(textoLector, textoEjemplar);
        if (!v.valido()) {
            return Optional.empty();
        }
        // TODO: aquí va el guardado real en la base de datos (ver la nota de la clase)
        return Optional.of(new PrestamoRegistradoDto(
                v.ejemplar().titulo(), v.lector().nombreCompleto(), v.ejemplar().codigoBarras(), v.fechaLimiteTexto()));
    }

    // ------------------------------------------------- reglas
    /** Plazo de devolución según el número de páginas: hasta 200 → 7 días, hasta 400 → 14, más de 400 → 21. */
    public static int plazoDias(int paginas) {
        if (paginas <= 200) return 7;
        if (paginas <= 400) return 14;
        return 21;
    }

    // ------------------------------------------------- búsquedas
    private LectorMock buscarLector(String texto) {
        String t = normalizar(texto);
        return LECTORES.stream()
                .filter(l -> normalizar(l.numero()).equals(t) || l.dni().equals(t))
                .findFirst().orElse(null);
    }

    /** Acepta el código de barras de la copia (BIB-000101) o el ISBN del título (elige una copia disponible). */
    private EjemplarMock buscarEjemplar(String texto) {
        String t = normalizar(texto);
        for (EjemplarMock e : EJEMPLARES) {
            if (normalizar(e.codigo()).equals(t)) return e;
        }
        EjemplarMock primera = null;
        for (EjemplarMock e : EJEMPLARES) {
            if (e.libro().isbn().equals(t)) {
                if ("DISPONIBLE".equals(e.estado())) return e;
                if (primera == null) primera = e;
            }
        }
        return primera;
    }

    // ------------------------------------------------- utilidades
    private VerificacionPrestamoDto armar(LectorMock l, EjemplarMock e, List<ControlDto> controles,
                                          int plazo, String fechaLimite, boolean completaReserva) {
        boolean valido = controles.stream().noneMatch(c -> "ERROR".equals(c.tipo()));
        LectorVentanillaDto lectorDto = l == null ? null : new LectorVentanillaDto(
                l.id(), l.nombre(), l.iniciales(), l.numero(), l.dni(), l.estado(), l.librosPrestados().size(), l.multas());
        EjemplarVentanillaDto ejemplarDto = e == null ? null : new EjemplarVentanillaDto(
                e.id(), e.codigo(), e.libro().isbn(), e.libro().titulo(), e.libro().autor(), e.libro().portada(),
                e.libro().paginas(), e.ubicacion(), e.estado());
        return new VerificacionPrestamoDto(lectorDto, ejemplarDto, controles, valido, plazo, fechaLimite, completaReserva);
    }

    private static String normalizar(String texto) {
        return texto == null ? "" : texto.trim().toUpperCase(ES).replace("-", "").replace(" ", "");
    }

    private static String limpio(String texto) {
        return texto == null ? "" : texto.trim();
    }

    private static String formato(LocalDate fecha) {
        return fecha.format(DateTimeFormatter.ofPattern("d MMM yyyy", ES)).replace(".", "");
    }
}