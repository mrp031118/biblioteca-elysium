package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.ControlDto;
import com.biblioteca.web.dto.PrestamoRegistradoDto;
import com.biblioteca.web.dto.VerificacionPrestamoDto;
import com.biblioteca.web.entity.Ejemplar;
import com.biblioteca.web.entity.HistorialLectura;
import com.biblioteca.web.entity.Libro;
import com.biblioteca.web.entity.Prestamo;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.EjemplarRepository;
import com.biblioteca.web.repository.HistorialLecturaRepository;
import com.biblioteca.web.repository.LibroRepository;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.ReservaRepository;
import com.biblioteca.web.repository.UsuarioRepository;
import com.biblioteca.web.security.UsuarioActual;

/**
 * Registro de préstamos en ventanilla, con datos reales.
 *
 * registrar() es UNA transacción: o se guarda todo o no se guarda nada.
 *   1. inserta el préstamo (entregado_por = recepcionista de la sesión, fecha_limite según las páginas)
 *   2. cambia el ejemplar a PRESTADO
 *   3. si el lector tenía ese título reservado y listo para recoger, la reserva pasa a COMPLETADA
 *   4. anota el libro en el historial de lectura del lector
 */
@Service
public class PrestamoVentanillaService {

    private static final int MAX_PRESTAMOS = LectorService.MAX_PRESTAMOS;   // regla: máx. 3
    private static final List<Reserva.Estado> RESERVA_EN_CURSO = List.of(Reserva.Estado.EN_COLA, Reserva.Estado.DISPONIBLE);
    private static final Locale ES = Locale.forLanguageTag("es-PE");

    private final VentanillaApoyo apoyo;
    private final UsuarioActual usuarioActual;
    private final UsuarioRepository usuarios;
    private final LibroRepository libros;
    private final EjemplarRepository ejemplares;
    private final PrestamoRepository prestamos;
    private final ReservaRepository reservas;
    private final HistorialLecturaRepository lecturas;
    private final FilaReservasService fila;

    public PrestamoVentanillaService(VentanillaApoyo apoyo, UsuarioActual usuarioActual, UsuarioRepository usuarios,
                                     LibroRepository libros, EjemplarRepository ejemplares,
                                     PrestamoRepository prestamos, ReservaRepository reservas,
                                     HistorialLecturaRepository lecturas, FilaReservasService fila) {
        this.apoyo = apoyo;
        this.usuarioActual = usuarioActual;
        this.usuarios = usuarios;
        this.libros = libros;
        this.ejemplares = ejemplares;
        this.prestamos = prestamos;
        this.reservas = reservas;
        this.lecturas = lecturas;
        this.fila = fila;
    }

    /** Lo que resultó de revisar las reglas, con las entidades a mano para poder guardar. */
    private record Revision(VerificacionPrestamoDto dto, Usuario lector, Ejemplar ejemplar, Reserva reservaLista,
                            LocalDate fechaLimite) {
    }

    // ------------------------------------------------- verificar
    /** Paso 1 de la pantalla: revisa todas las reglas y NO guarda nada. */
    @Transactional(readOnly = true)
    public VerificacionPrestamoDto verificar(String textoLector, String textoEjemplar) {
        return revisar(apoyo.buscarLector(textoLector), buscarEjemplar(textoEjemplar), textoLector, textoEjemplar).dto();
    }

    // ------------------------------------------------- registrar
    /**
     * Paso 2: vuelve a revisar todo (nunca se confía solo en lo que mostró la pantalla) y, si está bien, guarda.
     * Devuelve vacío si algo cambió y ya no se puede prestar.
     */
    @Transactional
    public Optional<PrestamoRegistradoDto> registrar(String textoLector, String textoEjemplar) {
        Usuario lector = apoyo.buscarLector(textoLector);
        Ejemplar ejemplar = buscarEjemplar(textoEjemplar);
        if (lector != null && ejemplar != null) {
            // Se toman el lector y el libro: mientras dure esta transacción, ninguna otra ventanilla puede
            // prestarle al mismo lector ni mover las copias o la fila de este título.
            usuarios.bloquearPorId(lector.getId());
            libros.bloquearPorId(ejemplar.getLibro().getId());
        }

        Revision r = revisar(lector, ejemplar, textoLector, textoEjemplar);
        if (!r.dto().valido()) {
            return Optional.empty();
        }

        // 1. El préstamo (fecha_prestamo y creado_en se completan solos al guardar)
        Prestamo p = new Prestamo();
        p.setUsuario(lector);
        p.setEjemplar(ejemplar);
        p.setEntregadoPor(usuarios.getReferenceById(usuarioActual.id()));      // auditoría: quién lo entregó
        p.setFechaPrestamo(LocalDate.now());
        p.setFechaLimite(r.fechaLimite());
        p.setEstado(Prestamo.Estado.ACTIVO);
        prestamos.save(p);

        // 2. La copia sale del estante
        ejemplar.setEstado(Ejemplar.Estado.PRESTADO);

        // 3. Si venía a recoger su reserva, queda completada
        if (r.reservaLista() != null) {
            r.reservaLista().setEstado(Reserva.Estado.COMPLETADA);
        }

        // 4. Historial de lectura del lector (libros físicos: se anotan al prestarse)
        HistorialLectura h = new HistorialLectura();
        h.setUsuario(lector);
        h.setLibro(ejemplar.getLibro());
        lecturas.save(h);

        return Optional.of(new PrestamoRegistradoDto(ejemplar.getLibro().getTitulo(), VentanillaApoyo.nombre(lector),
                ejemplar.getCodigoBarras(), VentanillaApoyo.fecha(r.fechaLimite())));
    }

    // ------------------------------------------------- reglas
    /** Plazo de devolución según el número de páginas: hasta 200 → 7 días, hasta 400 → 14, más de 400 → 21. */
    public static int plazoDias(int paginas) {
        if (paginas <= 200) return 7;
        if (paginas <= 400) return 14;
        return 21;
    }

    /** Revisa una por una las reglas del documento. Cada regla agrega un control OK, ERROR o AVISO. */
    private Revision revisar(Usuario lector, Ejemplar ejemplar, String textoLector, String textoEjemplar) {
        List<ControlDto> controles = new ArrayList<>();
        if (lector == null) {
            controles.add(ControlDto.error("No encontramos ningún lector con «" + VentanillaApoyo.limpio(textoLector)
                    + "». Revisa el número de lector o el DNI."));
        }
        if (ejemplar == null) {
            controles.add(ControlDto.error("No encontramos ningún ejemplar con «" + VentanillaApoyo.limpio(textoEjemplar)
                    + "». Revisa el código de barras o el ISBN."));
        }
        if (lector == null || ejemplar == null) {
            return armar(lector, ejemplar, controles, 0, null, null);
        }
        Libro libro = ejemplar.getLibro();

        // 1. Estado de la cuenta
        switch (lector.getEstado()) {
            case ACTIVO -> controles.add(ControlDto.ok("La cuenta del lector está activa."));
            case BLOQUEADO -> controles.add(ControlDto.error("La cuenta está bloqueada por retraso. Debe devolver sus libros y pagar sus multas."));
            case BLOQUEADO_PERMANENTE -> controles.add(ControlDto.error("La cuenta tiene un bloqueo permanente. Solo el administrador puede revisarlo."));
            default -> controles.add(ControlDto.error("La cuenta del lector está inactiva."));
        }

        // 2. Máximo 3 libros físicos
        int activos = (int) prestamos.countByUsuarioIdAndEstadoIn(lector.getId(), VentanillaApoyo.PRESTAMO_ABIERTO);
        if (activos >= MAX_PRESTAMOS) {
            controles.add(ControlDto.error("Ya tiene " + activos + " libros prestados (el máximo es " + MAX_PRESTAMOS + ")."));
        } else {
            controles.add(ControlDto.ok("Cupo disponible: " + activos + " de " + MAX_PRESTAMOS + " libros prestados."));
        }

        // 3. No repetir el mismo título (aunque sea otra copia)
        if (prestamos.existsByUsuarioIdAndEjemplarLibroIdAndEstadoIn(lector.getId(), libro.getId(),
                VentanillaApoyo.PRESTAMO_ABIERTO)) {
            controles.add(ControlDto.error("Ya tiene prestado «" + libro.getTitulo() + "» (no se presta el mismo título dos veces)."));
        } else {
            controles.add(ControlDto.ok("No repite ningún título que ya tenga prestado."));
        }

        // 4. Estado del ejemplar (se pregunta a la base, por si otra ventanilla lo acaba de prestar)
        if (ejemplares.existsByIdAndEstado(ejemplar.getId(), Ejemplar.Estado.DISPONIBLE)) {
            controles.add(ControlDto.ok("El ejemplar está disponible."));
        } else if (ejemplar.getEstado() == Ejemplar.Estado.DANADO) {
            controles.add(ControlDto.error("El ejemplar está dañado y no se puede prestar."));
        } else {
            controles.add(ControlDto.error("El ejemplar ya está prestado a otro lector."));
        }

        // 5. Reservas de ese título
        Reserva suya = reservas.findByUsuarioIdAndLibroIdAndEstadoIn(lector.getId(), libro.getId(), RESERVA_EN_CURSO)
                .orElse(null);
        Reserva reservaLista = null;
        if (suya != null && suya.getEstado() == Reserva.Estado.DISPONIBLE) {
            reservaLista = suya;
            controles.add(ControlDto.ok("Tenía este título reservado: el préstamo completa su reserva."));
        } else if (suya != null) {
            controles.add(ControlDto.error("Tiene este título en la cola de espera (puesto #" + suya.getPosicion()
                    + "). Debe esperar a que le avisen."));
        } else if (fila.libres(libro.getId()) == 0
                && reservas.countByLibroIdAndEstado(libro.getId(), Reserva.Estado.DISPONIBLE) > 0) {
            controles.add(ControlDto.error("Las copias disponibles de este título están apartadas para lectores con reserva (tienen 24 horas para recogerlas)."));
        } else {
            controles.add(ControlDto.ok("No hay reservas de otros lectores sobre este título."));
        }

        // 6. Avisos (no impiden el préstamo)
        BigDecimal deuda = apoyo.deuda(lector.getId());
        if (deuda.signum() > 0) {
            controles.add(ControlDto.aviso("Tiene multas pendientes por S/ " + deuda.setScale(2).toPlainString()
                    + ". Recuérdale que debe pagarlas en ventanilla."));
        }

        // 7. Plazo según las páginas
        int plazo = plazoDias(libro.getPaginas());
        return armar(lector, ejemplar, controles, plazo, LocalDate.now().plusDays(plazo), reservaLista);
    }

    private Revision armar(Usuario lector, Ejemplar ejemplar, List<ControlDto> controles, int plazo,
                           LocalDate fechaLimite, Reserva reservaLista) {
        boolean valido = controles.stream().noneMatch(c -> "ERROR".equals(c.tipo()));
        VerificacionPrestamoDto dto = new VerificacionPrestamoDto(
                lector == null ? null : apoyo.lectorDto(lector),
                ejemplar == null ? null : apoyo.ejemplarDto(ejemplar),
                controles, valido, plazo, fechaLimite == null ? "" : VentanillaApoyo.fecha(fechaLimite),
                reservaLista != null);
        return new Revision(dto, lector, ejemplar, reservaLista, fechaLimite);
    }

    // ------------------------------------------------- búsqueda
    /**
     * Acepta el código de barras de la copia (BIB-000001) o el ISBN del título, con o sin guiones.
     * Con el ISBN elige una copia DISPONIBLE; si no hay ninguna, devuelve otra para poder explicar por qué no se presta.
     */
    private Ejemplar buscarEjemplar(String texto) {
        String codigo = VentanillaApoyo.limpio(texto).toUpperCase(ES);
        if (codigo.isEmpty()) {
            return null;
        }
        Optional<Ejemplar> porCodigo = ejemplares.findByCodigoBarras(codigo);
        if (porCodigo.isPresent()) {
            return porCodigo.get();
        }
        String isbn = VentanillaApoyo.soloIsbn(texto);
        if (isbn.length() < 10) {
            return null;
        }
        List<Ejemplar> copias = libros.buscarPorIsbnSinGuiones(isbn)
                .map(l -> ejemplares.findByLibroIdOrderByIdAsc(l.getId()))
                .orElse(List.of());
        return copias.stream().filter(e -> e.getEstado() == Ejemplar.Estado.DISPONIBLE).findFirst()
                .orElse(copias.isEmpty() ? null : copias.get(0));
    }
}
