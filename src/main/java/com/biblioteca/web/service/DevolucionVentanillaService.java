package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.ControlDto;
import com.biblioteca.web.dto.DevolucionRegistradaDto;
import com.biblioteca.web.dto.EjemplarVentanillaDto;
import com.biblioteca.web.dto.LectorVentanillaDto;
import com.biblioteca.web.dto.VerificacionDevolucionDto;

/**
 * Registro de devoluciones en ventanilla.
 *
 * POR AHORA USA DATOS DE PRUEBA EN MEMORIA. Más adelante, buscar() consulta la base de datos y
 * registrar() se convierte en UNA transacción (@Transactional) que:
 *   1. cierra el préstamo: estado = 'DEVUELTO', fecha_devolucion = hoy, devuelto_en = ahora,
 *      recibido_por = recepcionista logueada (los 3 son obligatorios por ck_prestamo_devuelto)
 *   2. si hubo retraso: INSERT INTO multa (prestamo_id, dias_retraso, monto = dias x 4, estado = 'PENDIENTE')
 *   3. si el retraso llega a 3 días: usuario.estado = 'BLOQUEADO' y veces_bloqueado + 1
 *      (si ya tenía un bloqueo antes: 'BLOQUEADO_PERMANENTE')
 *   4. ejemplar.estado = 'DANADO' si llegó dañado; si no, 'DISPONIBLE'
 *   5. si no está dañado y hay cola (reserva EN_COLA del libro): la de menor posicion pasa a
 *      'DISPONIBLE' con fecha_vence = ahora + 24 h, y a las demás se les resta 1 a posicion
 */
@Service
public class DevolucionVentanillaService {

    private static final BigDecimal MULTA_POR_DIA = new BigDecimal("4");   // regla: S/ 4 por día
    private static final int DIAS_BLOQUEO = 3;                            // regla: bloqueo a los 3 días
    private static final Locale ES = Locale.forLanguageTag("es-PE");

    // ------------------------------------------------ datos de prueba
    private record LibroMock(Long id, String isbn, String titulo, String autor, String portada, int paginas) { }

    private record LectorMock(Long id, String nombre, String iniciales, String numero, String dni,
                              String estado, int vecesBloqueado, BigDecimal multas) { }

    /** Un préstamo abierto. diasParaLimite negativo = días de retraso. */
    private record PrestamoMock(Long id, String codigo, LibroMock libro, String ubicacion, LectorMock lector,
                                int diasDesdePrestamo, int diasParaLimite) { }

    private record ColaMock(Long libroId, String lector, int posicion) { }

    private static final LibroMock CIEN = new LibroMock(1L, "9788437604947", "Cien años de soledad", "Gabriel García Márquez", "teal", 471);
    private static final LibroMock RAYUELA = new LibroMock(2L, "9788437604954", "Rayuela", "Julio Cortázar", "arena", 600);
    private static final LibroMock TUNEL = new LibroMock(4L, "9789500722469", "El túnel", "Ernesto Sabato", "azul", 160);

    private static final LectorMock MARIA = new LectorMock(1L, "María González", "MG", "BN-2022-08471", "70123456", "ACTIVO", 0, BigDecimal.ZERO);
    private static final LectorMock CARLOS = new LectorMock(2L, "Carlos Méndez", "CM", "BN-2023-01532", "71234567", "ACTIVO", 0, BigDecimal.ZERO);
    private static final LectorMock PEDRO = new LectorMock(3L, "Pedro Salas", "PS", "BN-2021-00977", "45879632", "BLOQUEADO", 1, new BigDecimal("12.00"));
    private static final LectorMock LUCIA = new LectorMock(4L, "Lucía Ramos", "LR", "BN-2024-03310", "72589631", "ACTIVO", 0, new BigDecimal("8.00"));

    private static final List<PrestamoMock> PRESTAMOS = List.of(
            new PrestamoMock(1L, "BIB-000102", CIEN, "Estante A-2 · Literatura", MARIA, 4, 10),     // a tiempo
            new PrestamoMock(2L, "BIB-000203", RAYUELA, "Estante A-1 · Literatura", CARLOS, 15, -1), // 1 día: hay cola
            new PrestamoMock(3L, "BIB-000103", CIEN, "Estante A-2 · Literatura", PEDRO, 17, -3),     // 3 días: bloqueo
            new PrestamoMock(4L, "BIB-000402", TUNEL, "Estante A-1 · Literatura", LUCIA, 9, -2));    // 2 días: multa

    // Cola de espera de "Rayuela" (reserva EN_COLA ordenada por posicion)
    private static final List<ColaMock> COLA = List.of(
            new ColaMock(2L, "Andrea Torres", 1),
            new ColaMock(2L, "Diego Paredes", 2));

    /** Códigos de barras ya devueltos en esta sesión de prueba. */
    private final Set<String> devueltos = ConcurrentHashMap.newKeySet();

    // ------------------------------------------------- verificar
    public VerificacionDevolucionDto verificar(String texto) {
        List<ControlDto> controles = new ArrayList<>();
        PrestamoMock p = buscar(texto, controles);
        if (p == null) {
            return new VerificacionDevolucionDto(null, null, controles, false, "", "", 0, BigDecimal.ZERO, null, null, 0, "");
        }

        LocalDate hoy = LocalDate.now();
        int retraso = Math.max(0, -p.diasParaLimite());
        BigDecimal multa = MULTA_POR_DIA.multiply(BigDecimal.valueOf(retraso));

        List<ColaMock> cola = COLA.stream().filter(c -> c.libroId().equals(p.libro().id())).toList();
        String reservaLector = cola.isEmpty() ? null : cola.get(0).lector();

        int activos = (int) PRESTAMOS.stream()
                .filter(x -> x.lector().id().equals(p.lector().id()) && !devueltos.contains(normalizar(x.codigo())))
                .count();
        LectorVentanillaDto lector = new LectorVentanillaDto(p.lector().id(), p.lector().nombre(), p.lector().iniciales(),
                p.lector().numero(), p.lector().dni(), p.lector().estado(), activos, p.lector().multas());
        EjemplarVentanillaDto ejemplar = new EjemplarVentanillaDto(p.id(), p.codigo(), p.libro().isbn(), p.libro().titulo(),
                p.libro().autor(), p.libro().portada(), p.libro().paginas(), p.ubicacion(), "PRESTADO");

        return new VerificacionDevolucionDto(lector, ejemplar, controles, true,
                formato(hoy.minusDays(p.diasDesdePrestamo())), formato(hoy.plusDays(p.diasParaLimite())),
                retraso, multa, bloqueoTexto(p.lector(), retraso), reservaLector, cola.size(), p.ubicacion());
    }

    // ------------------------------------------------- registrar
    /** Vuelve a verificar (nunca se confía solo en lo que mostró la pantalla) y registra si todo está bien. */
    public Optional<DevolucionRegistradaDto> registrar(String texto, boolean danado) {
        VerificacionDevolucionDto v = verificar(texto);
        if (!v.valido()) {
            return Optional.empty();
        }
        // TODO: aquí va el guardado real en la base de datos (ver la nota de la clase)
        devueltos.add(normalizar(v.ejemplar().codigoBarras()));

        String destino;
        if (danado) {
            destino = "Quedó marcado como dañado y no vuelve al inventario. Llévalo a revisión.";
        } else if (v.reservaLector() != null) {
            destino = "Apártalo para «" + v.reservaLector() + "» (puesto #1 de la cola): tiene 24 horas para recogerlo. Avísale.";
        } else {
            destino = "Guárdalo en «" + v.ubicacionSugerida() + "».";
        }
        return Optional.of(new DevolucionRegistradaDto(v.ejemplar().titulo(), v.lector().nombreCompleto(),
                v.ejemplar().codigoBarras(), v.diasRetraso(), v.multa(), v.bloqueoTexto(), destino, danado));
    }

    // ------------------------------------------------- reglas
    /** Bloqueo a los 3 días de retraso; el segundo bloqueo es permanente. */
    private static String bloqueoTexto(LectorMock lector, int retraso) {
        if (retraso < DIAS_BLOQUEO) {
            return null;
        }
        if (!"ACTIVO".equals(lector.estado())) {
            return "La cuenta ya está bloqueada. Se desbloquea al pagar la multa en el módulo Multas.";
        }
        return lector.vecesBloqueado() >= 1
                ? "Con " + retraso + " días de retraso la cuenta pasa a bloqueo PERMANENTE (es su segundo bloqueo)."
                : "Con " + retraso + " días de retraso la cuenta se bloquea (primer bloqueo). Se desbloquea al pagar la multa en el módulo Multas.";
    }

    // ------------------------------------------------- búsqueda
    /** Acepta el código de barras de la copia o el ISBN (solo si hay una única copia prestada de ese título). */
    private PrestamoMock buscar(String texto, List<ControlDto> controles) {
        String t = normalizar(texto);
        List<PrestamoMock> abiertos = PRESTAMOS.stream().filter(p -> !devueltos.contains(normalizar(p.codigo()))).toList();

        for (PrestamoMock p : abiertos) {
            if (normalizar(p.codigo()).equals(t)) return p;
        }
        if (PRESTAMOS.stream().anyMatch(p -> normalizar(p.codigo()).equals(t))) {
            controles.add(ControlDto.error("El ejemplar «" + limpio(texto) + "» ya fue devuelto: no tiene un préstamo abierto."));
            return null;
        }
        List<PrestamoMock> porIsbn = abiertos.stream().filter(p -> p.libro().isbn().equals(t)).toList();
        if (porIsbn.size() == 1) return porIsbn.get(0);
        if (porIsbn.size() > 1) {
            controles.add(ControlDto.error("Hay " + porIsbn.size() + " copias prestadas de «" + porIsbn.get(0).libro().titulo()
                    + "». Escanea el código de barras de la copia que devuelve el lector."));
            return null;
        }
        controles.add(ControlDto.error("No encontramos un préstamo abierto para «" + limpio(texto)
                + "». Revisa el código de barras o confirma que el libro figure como prestado."));
        return null;
    }

    // ------------------------------------------------- utilidades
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