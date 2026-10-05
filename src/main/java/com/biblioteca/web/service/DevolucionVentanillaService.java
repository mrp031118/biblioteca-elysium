package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.ControlDto;
import com.biblioteca.web.dto.DevolucionRegistradaDto;
import com.biblioteca.web.dto.VerificacionDevolucionDto;
import com.biblioteca.web.entity.Ejemplar;
import com.biblioteca.web.entity.Libro;
import com.biblioteca.web.entity.Multa;
import com.biblioteca.web.entity.Prestamo;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.EjemplarRepository;
import com.biblioteca.web.repository.LibroRepository;
import com.biblioteca.web.repository.MultaRepository;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.ReservaRepository;
import com.biblioteca.web.repository.UsuarioRepository;
import com.biblioteca.web.security.UsuarioActual;

/**
 * Registro de devoluciones en ventanilla, con datos reales.
 *
 * registrar() es UNA transacción: o se guarda todo o no se guarda nada.
 *   1. cierra el préstamo: estado = 'DEVUELTO', fecha_devolucion = hoy, devuelto_en = ahora,
 *      recibido_por = recepcionista de la sesión (los 3 son obligatorios por ck_prestamo_devuelto)
 *   2. si hubo retraso: guarda la multa (dias_retraso, monto = días x S/ 4, estado = 'PENDIENTE')
 *   3. si el retraso llega a 3 días: usuario.estado = 'BLOQUEADO' y veces_bloqueado + 1
 *      (si ya había tenido un bloqueo antes: 'BLOQUEADO_PERMANENTE')
 *   4. ejemplar.estado = 'DANADO' si llegó dañado; si no, 'DISPONIBLE'
 *   5. si no está dañado y hay fila de espera, la copia se aparta para el primero (24 h para recogerla)
 */
@Service
public class DevolucionVentanillaService {

    private static final int DIAS_BLOQUEO = 3;                            // regla: bloqueo a los 3 días
    private static final Locale ES = Locale.forLanguageTag("es-PE");

    private final VentanillaApoyo apoyo;
    private final UsuarioActual usuarioActual;
    private final UsuarioRepository usuarios;
    private final LibroRepository libros;
    private final EjemplarRepository ejemplares;
    private final PrestamoRepository prestamos;
    private final ReservaRepository reservas;
    private final MultaRepository multas;
    private final FilaReservasService fila;

    public DevolucionVentanillaService(VentanillaApoyo apoyo, UsuarioActual usuarioActual, UsuarioRepository usuarios,
                                       LibroRepository libros, EjemplarRepository ejemplares,
                                       PrestamoRepository prestamos, ReservaRepository reservas,
                                       MultaRepository multas, FilaReservasService fila) {
        this.apoyo = apoyo;
        this.usuarioActual = usuarioActual;
        this.usuarios = usuarios;
        this.libros = libros;
        this.ejemplares = ejemplares;
        this.prestamos = prestamos;
        this.reservas = reservas;
        this.multas = multas;
        this.fila = fila;
    }

    // ------------------------------------------------- verificar
    /** Paso 1 de la pantalla: muestra multa, bloqueo, fila de espera y estante. NO guarda nada. */
    @Transactional(readOnly = true)
    public VerificacionDevolucionDto verificar(String texto) {
        List<ControlDto> controles = new ArrayList<>();
        Prestamo p = buscar(texto, controles);
        if (p == null) {
            return new VerificacionDevolucionDto(null, null, controles, false, "", "", 0, BigDecimal.ZERO, null, null, 0, "");
        }
        Usuario lector = p.getUsuario();
        Ejemplar ejemplar = p.getEjemplar();
        int retraso = VentanillaApoyo.diasRetraso(p);

        List<Reserva> cola = reservas.findByLibroIdAndEstadoOrderByPosicionAsc(ejemplar.getLibro().getId(),
                Reserva.Estado.EN_COLA);
        String primero = cola.isEmpty() ? null : VentanillaApoyo.nombre(cola.get(0).getUsuario());

        return new VerificacionDevolucionDto(apoyo.lectorDto(lector), apoyo.ejemplarDto(ejemplar), controles, true,
                VentanillaApoyo.fecha(p.getFechaPrestamo()), VentanillaApoyo.fecha(p.getFechaLimite()),
                retraso, multa(retraso), bloqueoTexto(lector, retraso), primero, cola.size(),
                VentanillaApoyo.ubicacion(ejemplar));
    }

    // ------------------------------------------------- registrar
    /**
     * Paso 2: vuelve a buscar el préstamo (nunca se confía solo en lo que mostró la pantalla) y lo cierra.
     * Devuelve vacío si ya no hay un préstamo abierto para ese ejemplar (por ejemplo, si ya se devolvió).
     */
    @Transactional
    public Optional<DevolucionRegistradaDto> registrar(String texto, boolean danado) {
        Prestamo encontrado = buscar(texto, new ArrayList<>());
        if (encontrado == null) {
            return Optional.empty();
        }
        Long prestamoId = encontrado.getId();
        Ejemplar ejemplar = encontrado.getEjemplar();
        Libro libro = ejemplar.getLibro();

        // Se toman el lector y el libro: nadie más mueve su cuenta ni la fila de este título mientras tanto
        Usuario lector = usuarios.bloquearPorId(encontrado.getUsuario().getId()).orElseThrow();
        libros.bloquearPorId(libro.getId());

        // Con todo tomado, se confirma en la base que el préstamo sigue abierto (dos clics o dos ventanillas a la vez)
        Prestamo p = prestamos.findByEjemplarIdAndEstadoIn(ejemplar.getId(), VentanillaApoyo.PRESTAMO_ABIERTO)
                .filter(x -> x.getId().equals(prestamoId) && x.getEstado() != Prestamo.Estado.DEVUELTO)
                .orElse(null);
        if (p == null) {
            return Optional.empty();
        }

        int retraso = VentanillaApoyo.diasRetraso(p);
        BigDecimal monto = multa(retraso);
        String bloqueo = bloqueoTexto(lector, retraso);

        // 1. Cierra el préstamo
        p.setEstado(Prestamo.Estado.DEVUELTO);
        p.setFechaDevolucion(LocalDate.now());
        p.setDevueltoEn(LocalDateTime.now());
        p.setRecibidoPor(usuarios.getReferenceById(usuarioActual.id()));          // auditoría: quién lo recibió

        // 2. Multa por retraso (una sola fila por préstamo: si ya existía, se actualiza)
        if (retraso > 0) {
            Multa m = multas.findByPrestamoId(p.getId()).orElseGet(Multa::new);
            if (m.getEstado() != Multa.Estado.PAGADA) {
                m.setPrestamo(p);
                m.setDiasRetraso(retraso);
                m.setMonto(monto);
                m.setEstado(Multa.Estado.PENDIENTE);
                multas.save(m);
            }
        }

        // 3. Bloqueo a los 3 días de retraso; el segundo bloqueo es permanente
        if (retraso >= DIAS_BLOQUEO && lector.getEstado() == Usuario.Estado.ACTIVO) {
            lector.setEstado(lector.getVecesBloqueado() >= 1 ? Usuario.Estado.BLOQUEADO_PERMANENTE
                                                             : Usuario.Estado.BLOQUEADO);
            lector.setVecesBloqueado(lector.getVecesBloqueado() + 1);
        }

        // 4. La copia vuelve al inventario (o queda fuera, si llegó dañada)
        ejemplar.setEstado(danado ? Ejemplar.Estado.DANADO : Ejemplar.Estado.DISPONIBLE);
        ejemplares.flush();                                    // que la fila de espera ya cuente esta copia

        // 5. ¿Qué hace ahora la recepcionista con el libro?
        String destino;
        if (danado) {
            destino = "Quedó marcado como dañado y no vuelve al inventario. Llévalo a revisión.";
        } else {
            List<Reserva> cola = reservas.findByLibroIdAndEstadoOrderByPosicionAsc(libro.getId(), Reserva.Estado.EN_COLA);
            String primero = cola.isEmpty() ? null : VentanillaApoyo.nombre(cola.get(0).getUsuario());
            boolean apartado = fila.avanzar(libro.getId()) > 0;          // el primero pasa a DISPONIBLE con sus 24 h
            destino = apartado
                    ? "Apártalo para «" + primero + "» (puesto #1 de la cola): tiene 24 horas para recogerlo. Avísale."
                    : "Guárdalo en «" + VentanillaApoyo.ubicacion(ejemplar) + "».";
        }

        return Optional.of(new DevolucionRegistradaDto(libro.getTitulo(), VentanillaApoyo.nombre(lector),
                ejemplar.getCodigoBarras(), retraso, monto, bloqueo, destino, danado));
    }

    // ------------------------------------------------- reglas
    private static BigDecimal multa(int diasRetraso) {
        return VentanillaApoyo.MULTA_POR_DIA.multiply(BigDecimal.valueOf(diasRetraso));
    }

    /** Bloqueo a los 3 días de retraso; el segundo bloqueo es permanente. Null si no llega a 3 días. */
    private static String bloqueoTexto(Usuario lector, int retraso) {
        if (retraso < DIAS_BLOQUEO) {
            return null;
        }
        if (lector.getEstado() != Usuario.Estado.ACTIVO) {
            return "La cuenta ya está bloqueada. Se desbloquea al pagar la multa en el módulo Multas.";
        }
        return lector.getVecesBloqueado() >= 1
                ? "Con " + retraso + " días de retraso la cuenta pasa a bloqueo PERMANENTE (es su segundo bloqueo)."
                : "Con " + retraso + " días de retraso la cuenta se bloquea (primer bloqueo). Se desbloquea al pagar la multa en el módulo Multas.";
    }

    // ------------------------------------------------- búsqueda
    /**
     * Busca el préstamo abierto. Acepta el código de barras de la copia o el ISBN
     * (el ISBN solo sirve si hay una única copia prestada de ese título).
     * Si no lo encuentra, deja en "controles" el motivo.
     */
    private Prestamo buscar(String texto, List<ControlDto> controles) {
        String escrito = VentanillaApoyo.limpio(texto);
        if (escrito.isEmpty()) {
            controles.add(ControlDto.error("Escanea o escribe el código de barras del ejemplar."));
            return null;
        }

        Optional<Ejemplar> porCodigo = ejemplares.findByCodigoBarras(escrito.toUpperCase(ES));
        if (porCodigo.isPresent()) {
            Optional<Prestamo> abierto = prestamos.findByEjemplarIdAndEstadoIn(porCodigo.get().getId(),
                    VentanillaApoyo.PRESTAMO_ABIERTO);
            if (abierto.isEmpty()) {
                controles.add(ControlDto.error("El ejemplar «" + escrito + "» no tiene un préstamo abierto: ya fue devuelto o nunca se prestó."));
            }
            return abierto.orElse(null);
        }

        String isbn = VentanillaApoyo.soloIsbn(escrito);
        Libro libro = isbn.length() < 10 ? null : libros.buscarPorIsbnSinGuiones(isbn).orElse(null);
        if (libro != null) {
            List<Prestamo> abiertos = prestamos.findByEjemplarLibroIdAndEstadoIn(libro.getId(),
                    VentanillaApoyo.PRESTAMO_ABIERTO);
            if (abiertos.size() == 1) {
                return abiertos.get(0);
            }
            if (abiertos.size() > 1) {
                controles.add(ControlDto.error("Hay " + abiertos.size() + " copias prestadas de «" + libro.getTitulo()
                        + "». Escanea el código de barras de la copia que devuelve el lector."));
                return null;
            }
        }
        controles.add(ControlDto.error("No encontramos un préstamo abierto para «" + escrito
                + "». Revisa el código de barras o confirma que el libro figure como prestado."));
        return null;
    }
}
