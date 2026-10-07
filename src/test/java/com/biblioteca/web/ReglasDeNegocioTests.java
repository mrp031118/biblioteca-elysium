package com.biblioteca.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.CobroMultaRegistradoDto;
import com.biblioteca.web.dto.AdminCatalogoDto;
import com.biblioteca.web.dto.AdminCatalogoDto.LibroForm;
import com.biblioteca.web.dto.DevolucionRegistradaDto;
import com.biblioteca.web.dto.PrestamoListaDto;
import com.biblioteca.web.dto.VerificacionPrestamoDto;
import com.biblioteca.web.entity.Ejemplar;
import com.biblioteca.web.entity.Autor;
import com.biblioteca.web.entity.Editorial;
import com.biblioteca.web.entity.Libro;
import com.biblioteca.web.entity.Multa;
import com.biblioteca.web.entity.Prestamo;
import com.biblioteca.web.entity.Reserva;
import com.biblioteca.web.entity.Rol;
import com.biblioteca.web.entity.Ubicacion;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.EjemplarRepository;
import com.biblioteca.web.repository.AutorRepository;
import com.biblioteca.web.repository.EditorialRepository;
import com.biblioteca.web.repository.LibroRepository;
import com.biblioteca.web.repository.MultaRepository;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.ReservaRepository;
import com.biblioteca.web.repository.RolRepository;
import com.biblioteca.web.repository.UbicacionRepository;
import com.biblioteca.web.repository.UsuarioRepository;
import com.biblioteca.web.security.UsuarioPrincipal;
import com.biblioteca.web.service.DevolucionVentanillaService;
import com.biblioteca.web.service.AdminCatalogoService;
import com.biblioteca.web.service.InventarioVentanillaService;
import com.biblioteca.web.service.LectorService;
import com.biblioteca.web.service.MultaVentanillaService;
import com.biblioteca.web.service.PrestamoVentanillaService;
import com.biblioteca.web.service.PrestamosConsultaService;
import com.biblioteca.web.tareas.ReglasAutomaticasService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * PASO 7 - Pruebas de las reglas de negocio (sección 2 del documento de diseño).
 *
 * Cómo funcionan:
 *  - Levantan la aplicación completa y usan la base PostgreSQL REAL (la de application.properties),
 *    así también se prueban las consultas, los CHECK y los índices únicos.
 *  - Cada prueba crea sus propios lectores, libros y copias (nunca usa a María ni a Ana).
 *  - @Transactional: al terminar cada prueba se hace ROLLBACK. No queda NADA guardado en la base.
 *  - Las tareas programadas se dejan "dormidas" (inicio-ms) para que no se crucen con las pruebas;
 *    sus reglas se prueban llamándolas directamente.
 *
 * Para ejecutarlas:  ./mvnw test      (PostgreSQL debe estar encendido)
 */
@SpringBootTest(properties = {
        "app.tareas.inicio-ms=86400000",       // las tareas automáticas no arrancan durante las pruebas
        "app.semilla.activa=false",
        "spring.jpa.show-sql=false"
})
@Transactional
class ReglasDeNegocioTests {

    private static final List<Prestamo.Estado> ABIERTO = List.of(Prestamo.Estado.ACTIVO, Prestamo.Estado.VENCIDO);
    private static final List<Reserva.Estado> EN_CURSO = List.of(Reserva.Estado.EN_COLA, Reserva.Estado.DISPONIBLE);
    /** Para inventar DNI, correos y códigos que no se repitan entre pruebas. */
    private static final AtomicLong CONTADOR = new AtomicLong(System.nanoTime() % 10_000_000L);

    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private UbicacionRepository ubicaciones;
    @Autowired private LibroRepository libros;
    @Autowired private EjemplarRepository ejemplares;
    @Autowired private PrestamoRepository prestamos;
    @Autowired private ReservaRepository reservas;
    @Autowired private MultaRepository multas;

    @Autowired private PrestamoVentanillaService prestamoService;
    @Autowired private DevolucionVentanillaService devolucionService;
    @Autowired private MultaVentanillaService multaService;
    @Autowired private LectorService lectorService;
    @Autowired private AdminCatalogoService adminCatalogo;
    @Autowired private EditorialRepository editoriales;
    @Autowired private AutorRepository autores;
    @Autowired private PrestamosConsultaService consultaPrestamos;
    @Autowired private InventarioVentanillaService inventarioService;
    @Autowired private ReglasAutomaticasService reglas;

    @PersistenceContext private EntityManager em;

    private Usuario recepcionista;

    @BeforeEach
    void preparar() {
        recepcionista = nuevoUsuario(Rol.Nombre.RECEPCIONISTA);
        entrarComo(recepcionista);
    }

    @AfterEach
    void cerrarSesion() {
        SecurityContextHolder.clearContext();
    }

    // =====================================================================================
    // PRÉSTAMOS
    // =====================================================================================

    @ParameterizedTest(name = "{0} páginas -> {1} días")
    @CsvSource({ "1, 7", "200, 7", "201, 14", "400, 14", "401, 21", "900, 21" })
    @DisplayName("Plazo de devolución según las páginas: hasta 200 = 7 días, hasta 400 = 14, más de 400 = 21")
    void plazoSegunPaginas(int paginas, int diasEsperados) {
        assertThat(PrestamoVentanillaService.plazoDias(paginas)).isEqualTo(diasEsperados);
    }

    @Test
    @DisplayName("Préstamo válido: se guarda con su fecha límite, la copia queda PRESTADO y se anota quién lo entregó")
    void prestamoValido() {
        Usuario lector = nuevoLector();
        Ejemplar copia = nuevaCopia(nuevoLibro(300));                    // 300 páginas -> 14 días

        assertThat(prestamoService.registrar(lector.getDni(), copia.getCodigoBarras())).isPresent();

        Prestamo p = prestamos.findByEjemplarIdAndEstadoIn(copia.getId(), ABIERTO).orElseThrow();
        assertThat(p.getUsuario().getId()).isEqualTo(lector.getId());
        assertThat(p.getFechaLimite()).isEqualTo(LocalDate.now().plusDays(14));
        assertThat(p.getEntregadoPor().getId()).isEqualTo(recepcionista.getId());
        assertThat(copia.getEstado()).isEqualTo(Ejemplar.Estado.PRESTADO);
    }

    @Test
    @DisplayName("Máximo 3 libros: con 3 préstamos abiertos no se le presta un cuarto")
    void maximoTresPrestamos() {
        Usuario lector = nuevoLector();
        for (int i = 0; i < 3; i++) {
            assertThat(prestamoService.registrar(lector.getDni(), nuevaCopia(nuevoLibro(150)).getCodigoBarras())).isPresent();
        }
        Ejemplar cuarta = nuevaCopia(nuevoLibro(150));

        VerificacionPrestamoDto v = prestamoService.verificar(lector.getDni(), cuarta.getCodigoBarras());
        assertThat(v.valido()).isFalse();
        assertThat(errores(v)).anyMatch(t -> t.contains("máximo"));
        assertThat(prestamoService.registrar(lector.getDni(), cuarta.getCodigoBarras())).isEmpty();
        assertThat(prestamos.countByUsuarioIdAndEstadoIn(lector.getId(), ABIERTO)).isEqualTo(3L);
        assertThat(cuarta.getEstado()).isEqualTo(Ejemplar.Estado.DISPONIBLE);
    }

    @Test
    @DisplayName("Sin duplicidad: no se presta otra copia de un título que el lector ya tiene")
    void noSePrestaElMismoTituloDosVeces() {
        Usuario lector = nuevoLector();
        Libro libro = nuevoLibro(250);
        Ejemplar copia1 = nuevaCopia(libro);
        Ejemplar copia2 = nuevaCopia(libro);
        assertThat(prestamoService.registrar(lector.getDni(), copia1.getCodigoBarras())).isPresent();

        VerificacionPrestamoDto v = prestamoService.verificar(lector.getDni(), copia2.getCodigoBarras());
        assertThat(v.valido()).isFalse();
        assertThat(errores(v)).anyMatch(t -> t.contains("mismo título"));
        assertThat(prestamoService.registrar(lector.getDni(), copia2.getCodigoBarras())).isEmpty();
    }

    @Test
    @DisplayName("Una cuenta bloqueada no puede llevarse libros")
    void cuentaBloqueadaNoRecibePrestamos() {
        Usuario lector = nuevoLector();
        lector.setEstado(Usuario.Estado.BLOQUEADO);
        usuarios.saveAndFlush(lector);
        Ejemplar copia = nuevaCopia(nuevoLibro(100));

        assertThat(prestamoService.verificar(lector.getDni(), copia.getCodigoBarras()).valido()).isFalse();
        assertThat(prestamoService.registrar(lector.getDni(), copia.getCodigoBarras())).isEmpty();
    }

    @Test
    @DisplayName("Un ejemplar dañado no se presta")
    void ejemplarDanadoNoSePresta() {
        Usuario lector = nuevoLector();
        Ejemplar copia = nuevaCopia(nuevoLibro(100));
        copia.setEstado(Ejemplar.Estado.DANADO);
        ejemplares.saveAndFlush(copia);

        VerificacionPrestamoDto v = prestamoService.verificar(lector.getDni(), copia.getCodigoBarras());
        assertThat(v.valido()).isFalse();
        assertThat(errores(v)).anyMatch(t -> t.contains("dañado"));
    }

    @Test
    @DisplayName("La copia apartada para una reserva solo se le presta a quien la reservó, y su reserva queda COMPLETADA")
    void copiaApartadaSoloParaQuienReservo() {
        Usuario ana = nuevoLector();
        Usuario beto = nuevoLector();
        Libro libro = nuevoLibro(180);
        Ejemplar unica = nuevaCopia(libro);

        entrarComo(ana);
        assertThat(lectorService.reservarLibro(libro.getId()).ok()).isTrue();
        Reserva reserva = reservaEnCurso(ana, libro);
        assertThat(reserva.getEstado()).isEqualTo(Reserva.Estado.DISPONIBLE);

        entrarComo(recepcionista);
        assertThat(prestamoService.verificar(beto.getDni(), unica.getCodigoBarras()).valido()).isFalse();

        VerificacionPrestamoDto v = prestamoService.verificar(ana.getDni(), unica.getCodigoBarras());
        assertThat(v.valido()).isTrue();
        assertThat(v.completaReserva()).isTrue();
        assertThat(prestamoService.registrar(ana.getDni(), unica.getCodigoBarras())).isPresent();
        assertThat(reserva.getEstado()).isEqualTo(Reserva.Estado.COMPLETADA);
    }

    // =====================================================================================
    // DEVOLUCIONES, MULTAS Y BLOQUEOS
    // =====================================================================================

    @Test
    @DisplayName("Devolución a tiempo: sin multa, la copia vuelve a DISPONIBLE y se anota quién la recibió")
    void devolucionATiempo() {
        Usuario lector = nuevoLector();
        Ejemplar copia = nuevaCopia(nuevoLibro(300));
        Prestamo p = prestamoAbierto(lector, copia, 5);                  // vence en 5 días

        DevolucionRegistradaDto d = devolucionService.registrar(copia.getCodigoBarras(), false).orElseThrow();

        assertThat(d.diasRetraso()).isZero();
        assertThat(p.getEstado()).isEqualTo(Prestamo.Estado.DEVUELTO);
        assertThat(p.getFechaDevolucion()).isEqualTo(LocalDate.now());
        assertThat(p.getDevueltoEn()).isNotNull();
        assertThat(p.getRecibidoPor().getId()).isEqualTo(recepcionista.getId());
        assertThat(copia.getEstado()).isEqualTo(Ejemplar.Estado.DISPONIBLE);
        assertThat(multas.findByPrestamoId(p.getId())).isEmpty();
        assertThat(lector.getEstado()).isEqualTo(Usuario.Estado.ACTIVO);
    }

    @Test
    @DisplayName("Multa de S/ 4 por día: 2 días de retraso = S/ 8 PENDIENTE, y la cuenta sigue activa")
    void multaPorDiaDeRetraso() {
        Usuario lector = nuevoLector();
        Ejemplar copia = nuevaCopia(nuevoLibro(300));
        Prestamo p = prestamoAbierto(lector, copia, -2);                 // venció hace 2 días

        DevolucionRegistradaDto d = devolucionService.registrar(copia.getCodigoBarras(), false).orElseThrow();

        assertThat(d.diasRetraso()).isEqualTo(2);
        Multa m = multas.findByPrestamoId(p.getId()).orElseThrow();
        assertThat(m.getDiasRetraso()).isEqualTo(2);
        assertThat(m.getMonto()).isEqualByComparingTo("8");
        assertThat(m.getEstado()).isEqualTo(Multa.Estado.PENDIENTE);
        assertThat(lector.getEstado()).isEqualTo(Usuario.Estado.ACTIVO);
    }

    @Test
    @DisplayName("Bloqueo a los 3 días de retraso: la cuenta pasa a BLOQUEADO y se cuenta el bloqueo")
    void bloqueoALosTresDias() {
        Usuario lector = nuevoLector();
        Ejemplar copia = nuevaCopia(nuevoLibro(300));
        Prestamo p = prestamoAbierto(lector, copia, -3);

        devolucionService.registrar(copia.getCodigoBarras(), false).orElseThrow();

        assertThat(multas.findByPrestamoId(p.getId()).orElseThrow().getMonto()).isEqualByComparingTo("12");
        assertThat(lector.getEstado()).isEqualTo(Usuario.Estado.BLOQUEADO);
        assertThat(lector.getVecesBloqueado()).isEqualTo(1);
    }

    @Test
    @DisplayName("El segundo bloqueo es PERMANENTE")
    void segundoBloqueoEsPermanente() {
        Usuario lector = nuevoLector();
        lector.setVecesBloqueado(1);                                     // ya tuvo un bloqueo antes
        usuarios.saveAndFlush(lector);
        Ejemplar copia = nuevaCopia(nuevoLibro(300));
        prestamoAbierto(lector, copia, -4);

        devolucionService.registrar(copia.getCodigoBarras(), false).orElseThrow();

        assertThat(lector.getEstado()).isEqualTo(Usuario.Estado.BLOQUEADO_PERMANENTE);
        assertThat(lector.getVecesBloqueado()).isEqualTo(2);
    }

    @Test
    @DisplayName("Devolución de un libro dañado: la copia queda DANADO y no se le aparta a nadie de la fila")
    void devolucionDeLibroDanado() {
        Usuario lector = nuevoLector();
        Usuario enEspera = nuevoLector();
        Libro libro = nuevoLibro(300);
        Ejemplar unica = nuevaCopia(libro);
        prestamoAbierto(lector, unica, 5);
        Reserva espera = reservaDirecta(enEspera, libro, Reserva.Estado.EN_COLA, 1, null);

        DevolucionRegistradaDto d = devolucionService.registrar(unica.getCodigoBarras(), true).orElseThrow();

        assertThat(d.danado()).isTrue();
        assertThat(unica.getEstado()).isEqualTo(Ejemplar.Estado.DANADO);
        assertThat(espera.getEstado()).isEqualTo(Reserva.Estado.EN_COLA);
    }

    @Test
    @DisplayName("Un ejemplar que no está prestado no se puede devolver (ni devolver dos veces)")
    void noSeDevuelveDosVeces() {
        Usuario lector = nuevoLector();
        Ejemplar copia = nuevaCopia(nuevoLibro(300));
        prestamoAbierto(lector, copia, 5);

        assertThat(devolucionService.registrar(copia.getCodigoBarras(), false)).isPresent();
        assertThat(devolucionService.registrar(copia.getCodigoBarras(), false)).isEmpty();
        assertThat(devolucionService.verificar(copia.getCodigoBarras()).valido()).isFalse();
    }

    @Test
    @DisplayName("Cobro de multa: queda PAGADA con quién y cuándo, y la cuenta BLOQUEADO vuelve a ACTIVO")
    void cobroDesbloqueaLaCuenta() {
        Usuario lector = nuevoLector();
        Ejemplar copia = nuevaCopia(nuevoLibro(300));
        Prestamo p = prestamoAbierto(lector, copia, -3);
        devolucionService.registrar(copia.getCodigoBarras(), false).orElseThrow();
        assertThat(lector.getEstado()).isEqualTo(Usuario.Estado.BLOQUEADO);

        MultaVentanillaService.Resultado r = multaService.cobrar(lector.getId(), new BigDecimal("12.00"));

        assertThat(r.ok()).isTrue();
        CobroMultaRegistradoDto cobro = r.cobro();
        assertThat(cobro.monto()).isEqualByComparingTo("12");
        assertThat(cobro.desbloqueada()).isTrue();
        Multa m = multas.findByPrestamoId(p.getId()).orElseThrow();
        assertThat(m.getEstado()).isEqualTo(Multa.Estado.PAGADA);
        assertThat(m.getCobradoPor().getId()).isEqualTo(recepcionista.getId());
        assertThat(m.getCobradoEn()).isNotNull();
        assertThat(lector.getEstado()).isEqualTo(Usuario.Estado.ACTIVO);
        assertThat(lector.getVecesBloqueado()).isEqualTo(1);             // el bloqueo queda contado para la próxima vez
    }

    @Test
    @DisplayName("Cobro: si el monto no coincide con la deuda, no se cobra nada")
    void cobroConMontoDistintoSeRechaza() {
        Usuario lector = nuevoLector();
        Ejemplar copia = nuevaCopia(nuevoLibro(300));
        Prestamo p = prestamoAbierto(lector, copia, -1);
        devolucionService.registrar(copia.getCodigoBarras(), false).orElseThrow();

        assertThat(multaService.cobrar(lector.getId(), new BigDecimal("99.00")).ok()).isFalse();
        assertThat(multas.findByPrestamoId(p.getId()).orElseThrow().getEstado()).isEqualTo(Multa.Estado.PENDIENTE);
    }

    @Test
    @DisplayName("Cobro: el pago no levanta un bloqueo PERMANENTE (solo el administrador)")
    void cobroNoLevantaBloqueoPermanente() {
        Usuario lector = nuevoLector();
        lector.setVecesBloqueado(1);
        usuarios.saveAndFlush(lector);
        Ejemplar copia = nuevaCopia(nuevoLibro(300));
        prestamoAbierto(lector, copia, -3);
        devolucionService.registrar(copia.getCodigoBarras(), false).orElseThrow();
        assertThat(lector.getEstado()).isEqualTo(Usuario.Estado.BLOQUEADO_PERMANENTE);

        MultaVentanillaService.Resultado r = multaService.cobrar(lector.getId(), new BigDecimal("12.00"));

        assertThat(r.ok()).isTrue();
        assertThat(r.cobro().desbloqueada()).isFalse();
        assertThat(lector.getEstado()).isEqualTo(Usuario.Estado.BLOQUEADO_PERMANENTE);
    }

    // =====================================================================================
    // RESERVAS Y FILA DE ESPERA
    // =====================================================================================

    @Test
    @DisplayName("Reserva con copia libre: nace DISPONIBLE y vence a las 24 horas")
    void reservaConCopiaLibreTiene24Horas() {
        Usuario lector = nuevoLector();
        Libro libro = nuevoLibro(300);
        nuevaCopia(libro);

        entrarComo(lector);
        assertThat(lectorService.reservarLibro(libro.getId()).ok()).isTrue();

        Reserva r = reservaEnCurso(lector, libro);
        assertThat(r.getEstado()).isEqualTo(Reserva.Estado.DISPONIBLE);
        assertThat(r.getFechaVence()).isBetween(LocalDateTime.now().plusHours(24).minusMinutes(1),
                LocalDateTime.now().plusHours(24).plusMinutes(1));
    }

    @Test
    @DisplayName("Reserva sin copias libres: entra EN_COLA y cada lector recibe el puesto siguiente")
    void reservaSinCopiasEntraEnCola() {
        Usuario quienLoTiene = nuevoLector();
        Usuario primero = nuevoLector();
        Usuario segundo = nuevoLector();
        Libro libro = nuevoLibro(300);
        prestamoAbierto(quienLoTiene, nuevaCopia(libro), 5);

        entrarComo(primero);
        assertThat(lectorService.reservarLibro(libro.getId()).ok()).isTrue();
        entrarComo(segundo);
        assertThat(lectorService.reservarLibro(libro.getId()).ok()).isTrue();

        assertThat(reservaEnCurso(primero, libro).getEstado()).isEqualTo(Reserva.Estado.EN_COLA);
        assertThat(reservaEnCurso(primero, libro).getPosicion()).isEqualTo(1);
        assertThat(reservaEnCurso(segundo, libro).getPosicion()).isEqualTo(2);
    }

    @Test
    @DisplayName("No se reserva dos veces el mismo título, ni un título que ya se tiene prestado")
    void reservaDuplicadaSeRechaza() {
        Usuario lector = nuevoLector();
        Libro reservado = nuevoLibro(300);
        nuevaCopia(reservado);
        Libro prestado = nuevoLibro(300);
        prestamoAbierto(lector, nuevaCopia(prestado), 5);
        nuevaCopia(prestado);                                            // aunque quede otra copia libre

        entrarComo(lector);
        assertThat(lectorService.reservarLibro(reservado.getId()).ok()).isTrue();
        assertThat(lectorService.reservarLibro(reservado.getId()).ok()).isFalse();
        assertThat(lectorService.reservarLibro(prestado.getId()).ok()).isFalse();
    }

    @Test
    @DisplayName("Al devolver un libro con fila de espera, se aparta para el primero (24 h) y los demás suben un puesto")
    void devolucionApartaParaElPrimeroDeLaFila() {
        Usuario quienLoTiene = nuevoLector();
        Usuario primero = nuevoLector();
        Usuario segundo = nuevoLector();
        Libro libro = nuevoLibro(300);
        Ejemplar unica = nuevaCopia(libro);
        prestamoAbierto(quienLoTiene, unica, 5);
        Reserva r1 = reservaDirecta(primero, libro, Reserva.Estado.EN_COLA, 1, null);
        Reserva r2 = reservaDirecta(segundo, libro, Reserva.Estado.EN_COLA, 2, null);

        DevolucionRegistradaDto d = devolucionService.registrar(unica.getCodigoBarras(), false).orElseThrow();

        assertThat(d.destino()).contains("Apártalo");
        assertThat(r1.getEstado()).isEqualTo(Reserva.Estado.DISPONIBLE);
        assertThat(r1.getFechaVence()).isNotNull();
        assertThat(r2.getEstado()).isEqualTo(Reserva.Estado.EN_COLA);
        assertThat(r2.getPosicion()).isEqualTo(1);
    }

    @Test
    @DisplayName("Si el lector cancela su reserva lista para recoger, la copia pasa al siguiente de la fila")
    void cancelarReservaPasaLaCopiaAlSiguiente() {
        Usuario primero = nuevoLector();
        Usuario segundo = nuevoLector();
        Libro libro = nuevoLibro(300);
        nuevaCopia(libro);
        Reserva r1 = reservaDirecta(primero, libro, Reserva.Estado.DISPONIBLE, 1, LocalDateTime.now().plusHours(10));
        Reserva r2 = reservaDirecta(segundo, libro, Reserva.Estado.EN_COLA, 1, null);

        entrarComo(primero);
        lectorService.cancelarReserva(r1.getId());

        assertThat(r1.getEstado()).isEqualTo(Reserva.Estado.CANCELADA);
        assertThat(r2.getEstado()).isEqualTo(Reserva.Estado.DISPONIBLE);
        assertThat(r2.getFechaVence()).isNotNull();
    }

    @Test
    @DisplayName("Un lector no puede cancelar la reserva de otro")
    void nadieCancelaReservasAjenas() {
        Usuario duenio = nuevoLector();
        Usuario otro = nuevoLector();
        Libro libro = nuevoLibro(300);
        nuevaCopia(libro);
        Reserva r = reservaDirecta(duenio, libro, Reserva.Estado.DISPONIBLE, 1, LocalDateTime.now().plusHours(10));

        entrarComo(otro);
        lectorService.cancelarReserva(r.getId());

        assertThat(r.getEstado()).isEqualTo(Reserva.Estado.DISPONIBLE);
    }

    // =====================================================================================
    // INVENTARIO (alta de ejemplares)
    // =====================================================================================

    @Test
    @DisplayName("Alta de ejemplar: queda DISPONIBLE, a nombre de la recepcionista, y sube el stock del libro")
    void altaDeEjemplar() {
        Libro libro = nuevoLibro(300);
        String codigo = "TEST-" + CONTADOR.incrementAndGet();

        InventarioVentanillaService.Resultado r = inventarioService.registrarEjemplar(libro.getId(), codigo, ubicacion().getId());

        assertThat(r.ok()).isTrue();
        Ejemplar e = ejemplares.findByCodigoBarras(codigo).orElseThrow();
        assertThat(e.getEstado()).isEqualTo(Ejemplar.Estado.DISPONIBLE);
        assertThat(e.getRegistradoPor().getId()).isEqualTo(recepcionista.getId());
        assertThat(r.libro().disponibles()).isEqualTo(1);
        assertThat(r.libro().total()).isEqualTo(1);
    }

    @Test
    @DisplayName("Alta de ejemplar: no se repite un código de barras")
    void codigoDeBarrasNoSeRepite() {
        Libro libro = nuevoLibro(300);
        Ejemplar existente = nuevaCopia(libro);

        InventarioVentanillaService.Resultado r =
                inventarioService.registrarEjemplar(libro.getId(), existente.getCodigoBarras(), ubicacion().getId());

        assertThat(r.ok()).isFalse();
        assertThat(ejemplares.countByLibroIdAndEstado(libro.getId(), Ejemplar.Estado.DISPONIBLE)).isEqualTo(1L);
    }

    @Test
    @DisplayName("Alta de ejemplar con fila de espera: la copia nueva se aparta para el primero de la fila")
    void copiaNuevaVaParaElPrimeroDeLaFila() {
        Usuario quienLoTiene = nuevoLector();
        Usuario enEspera = nuevoLector();
        Libro libro = nuevoLibro(300);
        prestamoAbierto(quienLoTiene, nuevaCopia(libro), 5);
        Reserva espera = reservaDirecta(enEspera, libro, Reserva.Estado.EN_COLA, 1, null);

        InventarioVentanillaService.Resultado r = inventarioService.registrarEjemplar(
                libro.getId(), "TEST-" + CONTADOR.incrementAndGet(), ubicacion().getId());

        assertThat(r.ok()).isTrue();
        assertThat(espera.getEstado()).isEqualTo(Reserva.Estado.DISPONIBLE);
        assertThat(espera.getFechaVence()).isNotNull();
        assertThat(r.libro().disponibles()).isZero();                    // la copia existe, pero ya está apartada
    }

    // =====================================================================================
    // CONSULTA DE PRÉSTAMOS
    // =====================================================================================

    @Test
    @DisplayName("Consulta de préstamos: al buscar por DNI salen solo los de ese lector, con su estado y su multa hasta hoy")
    void consultaDePrestamosPorLector() {
        Usuario lector = nuevoLector();
        Usuario otro = nuevoLector();
        Ejemplar vencida = nuevaCopia(nuevoLibro(300));
        prestamoAbierto(lector, vencida, -2);                            // venció hace 2 días
        prestamoAbierto(lector, nuevaCopia(nuevoLibro(300)), 10);        // en plazo
        prestamoAbierto(otro, nuevaCopia(nuevoLibro(300)), 10);

        List<PrestamoListaDto> suyos = consultaPrestamos.lista(lector.getDni(), "ABIERTOS");

        assertThat(suyos.size()).isEqualTo(2);
        PrestamoListaDto primero = suyos.get(0);                         // lo más urgente primero
        assertThat(primero.codigoEjemplar()).isEqualTo(vencida.getCodigoBarras());
        assertThat(primero.estado()).isEqualTo("VENCIDO");
        assertThat(primero.dias()).isEqualTo(2);
        assertThat(primero.multa()).isEqualByComparingTo("8");
        assertThat(suyos.get(1).estado()).isEqualTo("EN_PLAZO");

        assertThat(consultaPrestamos.lista(lector.getDni(), "VENCIDOS").size()).isEqualTo(1);
        assertThat(consultaPrestamos.lista(lector.getDni(), "DEVUELTOS").size()).isEqualTo(0);

        devolucionService.registrar(vencida.getCodigoBarras(), false).orElseThrow();
        List<PrestamoListaDto> devueltos = consultaPrestamos.lista(lector.getDni(), "DEVUELTOS");
        assertThat(devueltos.size()).isEqualTo(1);
        assertThat(devueltos.get(0).estado()).isEqualTo("DEVUELTO");
        assertThat(devueltos.get(0).multa()).isEqualByComparingTo("8");
    }

    // =====================================================================================
    // ADMINISTRADOR: corregir lo que se registró mal
    // =====================================================================================

    @Test
    @DisplayName("Administrador: corrige los datos de un libro (título, páginas, categoría, año, autor y editorial)")
    void administradorCorrigeUnLibro() {
        Libro libro = nuevoLibro(300);
        Editorial editorial = new Editorial();
        editorial.setNombre("Editorial de prueba " + CONTADOR.incrementAndGet());
        editorial = editoriales.saveAndFlush(editorial);
        Autor autor = new Autor();
        autor.setNombre("Autor de prueba " + CONTADOR.incrementAndGet());
        autor = autores.saveAndFlush(autor);

        LibroForm f = new LibroForm();
        f.setId(libro.getId());
        f.setFormato("FISICO");
        f.setTitulo("Título corregido " + CONTADOR.incrementAndGet());
        f.setIsbn(String.format("979%010d", CONTADOR.incrementAndGet()));       // 13 dígitos
        f.setEditorialId(editorial.getId());
        f.setAutores(List.of(autor.getId()));
        f.setPaginas(150);
        f.setCategoria("Historia");
        f.setAnio(1999);
        f.setPortadaUrl("/img/portadas/prueba.jpg");

        AdminCatalogoDto.Resultado r = adminCatalogo.guardarLibro(f);

        assertThat(r.ok()).isTrue();
        assertThat(libro.getTitulo()).isEqualTo(f.getTitulo());
        assertThat(libro.getPaginas()).isEqualTo(150);
        assertThat(libro.getCategoria()).isEqualTo("Historia");
        assertThat(libro.getAnioPublicacion()).isEqualTo(1999);
        assertThat(libro.getEditorial().getId()).isEqualTo(editorial.getId());
        assertThat(libro.getAutores().size()).isEqualTo(1);

        // Otro libro no puede quedar con el mismo título
        Libro otro = nuevoLibro(300);
        f.setId(otro.getId());
        f.setIsbn(String.format("979%010d", CONTADOR.incrementAndGet()));
        assertThat(adminCatalogo.guardarLibro(f).ok()).isFalse();
    }

    @Test
    @DisplayName("Administrador: un libro con ejemplares no se elimina; uno registrado por error (sin copias) sí")
    void administradorEliminaSoloLibrosSinEjemplares() {
        Libro conCopias = nuevoLibro(300);
        nuevaCopia(conCopias);
        Libro porError = nuevoLibro(300);

        assertThat(adminCatalogo.eliminarLibro(conCopias.getId()).ok()).isFalse();
        assertThat(adminCatalogo.eliminarLibro(porError.getId()).ok()).isTrue();
        assertThat(libros.findById(porError.getId())).isEmpty();
        assertThat(libros.findById(conCopias.getId())).isPresent();
    }

    @Test
    @DisplayName("Administrador: corrige el código de una copia; no elimina la que ya se prestó ni retira la que está apartada")
    void administradorCorrigeEjemplares() {
        Usuario lector = nuevoLector();
        Ejemplar usada = nuevaCopia(nuevoLibro(300));
        prestamoAbierto(lector, usada, 5);
        devolucionService.registrar(usada.getCodigoBarras(), false).orElseThrow();

        // Ya se prestó una vez: no se elimina, pero sí se corrige y se puede marcar como dañada
        assertThat(adminCatalogo.eliminarEjemplar(usada.getId()).ok()).isFalse();
        String codigoNuevo = "TEST-" + CONTADOR.incrementAndGet();
        assertThat(adminCatalogo.guardarEjemplar(usada.getId(), codigoNuevo, ubicacion().getId(), "DANADO").ok()).isTrue();
        assertThat(usada.getCodigoBarras()).isEqualTo(codigoNuevo);
        assertThat(usada.getEstado()).isEqualTo(Ejemplar.Estado.DANADO);

        // Registrada por error y nunca prestada: se elimina
        Ejemplar porError = nuevaCopia(nuevoLibro(300));
        assertThat(adminCatalogo.eliminarEjemplar(porError.getId()).ok()).isTrue();
        assertThat(ejemplares.findById(porError.getId())).isEmpty();

        // Única copia, apartada para una reserva: no se puede retirar
        Libro reservado = nuevoLibro(300);
        Ejemplar apartada = nuevaCopia(reservado);
        reservaDirecta(nuevoLector(), reservado, Reserva.Estado.DISPONIBLE, 1, LocalDateTime.now().plusHours(10));
        assertThat(adminCatalogo.guardarEjemplar(apartada.getId(), apartada.getCodigoBarras(), ubicacion().getId(), "DANADO").ok()).isFalse();
        assertThat(adminCatalogo.eliminarEjemplar(apartada.getId()).ok()).isFalse();
        assertThat(apartada.getEstado()).isEqualTo(Ejemplar.Estado.DISPONIBLE);
    }

    // =====================================================================================
    // REGLAS AUTOMÁTICAS (lo que hacen las tareas programadas)
    // =====================================================================================

    @Test
    @DisplayName("Tarea: la reserva que nadie recogió en 24 h se cancela y la copia pasa al siguiente")
    void tareaVenceReservasDe24Horas() {
        Usuario noVino = nuevoLector();
        Usuario siguiente = nuevoLector();
        Libro libro = nuevoLibro(300);
        nuevaCopia(libro);
        Reserva vencida = reservaDirecta(noVino, libro, Reserva.Estado.DISPONIBLE, 1, LocalDateTime.now().minusHours(1));
        Reserva enCola = reservaDirecta(siguiente, libro, Reserva.Estado.EN_COLA, 1, null);

        reglas.vencerReservas();

        assertThat(vencida.getEstado()).isEqualTo(Reserva.Estado.CANCELADA);
        assertThat(enCola.getEstado()).isEqualTo(Reserva.Estado.DISPONIBLE);
        assertThat(enCola.getFechaVence()).isBetween(LocalDateTime.now().plusHours(24).minusMinutes(1),
                LocalDateTime.now().plusHours(24).plusMinutes(1));
    }

    @Test
    @DisplayName("Tarea: una reserva que todavía está dentro de sus 24 h no se toca")
    void tareaNoTocaReservasATiempo() {
        Usuario lector = nuevoLector();
        Libro libro = nuevoLibro(300);
        nuevaCopia(libro);
        Reserva r = reservaDirecta(lector, libro, Reserva.Estado.DISPONIBLE, 1, LocalDateTime.now().plusHours(2));

        reglas.vencerReservas();

        assertThat(r.getEstado()).isEqualTo(Reserva.Estado.DISPONIBLE);
    }

    @Test
    @DisplayName("Tarea: el préstamo con la fecha límite pasada queda VENCIDO; el que está en plazo sigue ACTIVO")
    void tareaMarcaPrestamosVencidos() {
        Usuario lector = nuevoLector();
        Prestamo atrasado = prestamoAbierto(lector, nuevaCopia(nuevoLibro(300)), -1);
        Prestamo enPlazo = prestamoAbierto(lector, nuevaCopia(nuevoLibro(300)), 0);      // vence hoy: aún está a tiempo

        reglas.marcarPrestamosVencidos();
        em.refresh(atrasado);            // el cambio lo hizo un UPDATE directo: se vuelve a leer de la base
        em.refresh(enPlazo);

        assertThat(atrasado.getEstado()).isEqualTo(Prestamo.Estado.VENCIDO);
        assertThat(enPlazo.getEstado()).isEqualTo(Prestamo.Estado.ACTIVO);
    }

    @Test
    @DisplayName("Tarea: bloquea al lector con 3 días de retraso, y no al que lleva solo 2")
    void tareaBloqueaALosTresDias() {
        Usuario conTres = nuevoLector();
        Usuario conDos = nuevoLector();
        prestamoAbierto(conTres, nuevaCopia(nuevoLibro(300)), -3);
        prestamoAbierto(conDos, nuevaCopia(nuevoLibro(300)), -2);

        reglas.bloquearPorRetraso();

        assertThat(conTres.getEstado()).isEqualTo(Usuario.Estado.BLOQUEADO);
        assertThat(conTres.getVecesBloqueado()).isEqualTo(1);
        assertThat(conDos.getEstado()).isEqualTo(Usuario.Estado.ACTIVO);

        reglas.bloquearPorRetraso();                                     // si la tarea corre otra vez, no vuelve a contar
        assertThat(conTres.getVecesBloqueado()).isEqualTo(1);
    }

    // =====================================================================================
    // AYUDAS: crean los datos de cada prueba (todo se deshace con el rollback)
    // =====================================================================================

    /** Deja a ese usuario como "el que inició sesión", igual que hace Spring Security después del login. */
    private void entrarComo(Usuario u) {
        List<SimpleGrantedAuthority> permisos = u.getRoles().stream()
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r.getNombre().name())).toList();
        UsuarioPrincipal principal = new UsuarioPrincipal(u.getId(), u.getCorreo(), u.getPasswordHash(),
                u.getNombres() + " " + u.getApellidos(), true, permisos);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, permisos));
    }

    private Usuario nuevoLector() {
        return nuevoUsuario(Rol.Nombre.LECTOR);
    }

    private Usuario nuevoUsuario(Rol.Nombre rol) {
        long n = CONTADOR.incrementAndGet();
        String dni = String.format("%08d", n % 100_000_000L);
        while (usuarios.existsByDni(dni)) {                              // por si ese DNI ya existe en tu base
            n = CONTADOR.incrementAndGet();
            dni = String.format("%08d", n % 100_000_000L);
        }
        Usuario u = new Usuario();
        u.setNombres("Prueba");
        u.setApellidos("Número " + n);
        u.setDni(dni);
        u.setCorreo("prueba." + n + "@pruebas.local");
        u.setTelefono("9" + String.format("%08d", n % 100_000_000L));
        u.setPasswordHash("sin-clave: esta cuenta solo existe durante la prueba");
        u.getRoles().add(roles.findByNombre(rol).orElseThrow());
        return usuarios.saveAndFlush(u);
    }

    private Libro nuevoLibro(int paginas) {
        long n = CONTADOR.incrementAndGet();
        Libro l = new Libro();
        l.setTitulo("Libro de prueba " + n);
        l.setIsbn("TEST" + n);                                           // los libros físicos exigen ISBN
        l.setPaginas(paginas);
        l.setFormato(Libro.Formato.FISICO);
        l.setPortadaUrl("/img/portadas/prueba.jpg");
        l.setCategoria("Pruebas");
        return libros.saveAndFlush(l);
    }

    private Ejemplar nuevaCopia(Libro libro) {
        Ejemplar e = new Ejemplar();
        e.setLibro(libro);
        e.setUbicacion(ubicacion());
        e.setRegistradoPor(recepcionista);
        e.setCodigoBarras("TEST-" + CONTADOR.incrementAndGet());
        return ejemplares.saveAndFlush(e);
    }

    private Ubicacion ubicacion() {
        List<Ubicacion> todas = ubicaciones.findAll();
        if (!todas.isEmpty()) {
            return todas.get(0);
        }
        Ubicacion u = new Ubicacion();
        u.setEstanteria("T-1");
        u.setSeccion("Pruebas");
        return ubicaciones.saveAndFlush(u);
    }

    /**
     * Un préstamo abierto guardado directamente (sin pasar por la ventanilla) para poder ponerle fechas del pasado.
     * diasParaLimite: 5 = vence en 5 días; -3 = venció hace 3 días.
     */
    private Prestamo prestamoAbierto(Usuario lector, Ejemplar copia, int diasParaLimite) {
        Prestamo p = new Prestamo();
        p.setUsuario(lector);
        p.setEjemplar(copia);
        p.setEntregadoPor(recepcionista);
        p.setFechaLimite(LocalDate.now().plusDays(diasParaLimite));
        p.setFechaPrestamo(p.getFechaLimite().minusDays(14));
        p.setEstado(Prestamo.Estado.ACTIVO);
        copia.setEstado(Ejemplar.Estado.PRESTADO);
        ejemplares.saveAndFlush(copia);
        return prestamos.saveAndFlush(p);
    }

    /** Una reserva guardada directamente, para armar filas y vencimientos a medida. */
    private Reserva reservaDirecta(Usuario lector, Libro libro, Reserva.Estado estado, int posicion, LocalDateTime vence) {
        Reserva r = new Reserva();
        r.setUsuario(lector);
        r.setLibro(libro);
        r.setEstado(estado);
        r.setPosicion(posicion);
        r.setFechaVence(vence);
        return reservas.saveAndFlush(r);
    }

    private Reserva reservaEnCurso(Usuario lector, Libro libro) {
        Optional<Reserva> r = reservas.findByUsuarioIdAndLibroIdAndEstadoIn(lector.getId(), libro.getId(), EN_CURSO);
        return r.orElseThrow(() -> new AssertionError("El lector no tiene una reserva en curso de ese libro"));
    }

    /** Los textos de los controles en ERROR de una verificación. */
    private static List<String> errores(VerificacionPrestamoDto v) {
        return v.controles().stream().filter(c -> "ERROR".equals(c.tipo())).map(c -> c.texto()).toList();
    }
}
