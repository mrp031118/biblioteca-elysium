package com.biblioteca.web.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.biblioteca.web.dto.AvisoVentanillaDto;
import com.biblioteca.web.dto.DetalleLectorMultaDto;
import com.biblioteca.web.dto.DevolucionRegistradaDto;
import com.biblioteca.web.dto.LibroFormDto;
import com.biblioteca.web.dto.PrestamoRegistradoDto;
import com.biblioteca.web.dto.RecepcionistaDto;
import com.biblioteca.web.service.CatalogoVentanillaService;
import com.biblioteca.web.service.DevolucionVentanillaService;
import com.biblioteca.web.service.InventarioVentanillaService;
import com.biblioteca.web.service.LectoresVentanillaService;
import com.biblioteca.web.service.MultaVentanillaService;
import com.biblioteca.web.service.PrestamoVentanillaService;
import com.biblioteca.web.service.RecepcionService;
import com.biblioteca.web.service.ReservaVentanillaService;

/** Pantallas del rol Recepcionista (todas las rutas empiezan con /recepcion). */
@Controller
@RequestMapping("/recepcion")
public class RecepcionController {

    private final RecepcionService recepcionService;
    private final PrestamoVentanillaService prestamoService;
    private final DevolucionVentanillaService devolucionService;
    private final ReservaVentanillaService reservaService;
    private final MultaVentanillaService multaService;
    private final InventarioVentanillaService inventarioService;
    private final LectoresVentanillaService lectorConsultaService;
    private final CatalogoVentanillaService catalogoService;

    public RecepcionController(RecepcionService recepcionService, PrestamoVentanillaService prestamoService,
                               DevolucionVentanillaService devolucionService,
                               ReservaVentanillaService reservaService,
                               MultaVentanillaService multaService,
                               InventarioVentanillaService inventarioService,
                               LectoresVentanillaService lectorConsultaService,
                               CatalogoVentanillaService catalogoService) {
        this.recepcionService = recepcionService;
        this.prestamoService = prestamoService;
        this.devolucionService = devolucionService;
        this.reservaService = reservaService;
        this.multaService = multaService;
        this.inventarioService = inventarioService;
        this.lectorConsultaService = lectorConsultaService;
        this.catalogoService = catalogoService;
    }

    // ---- Datos que necesitan TODAS las pantallas de la recepcionista (menú y barra superior) ----
    @ModelAttribute("recepcionista")
    public RecepcionistaDto recepcionista() {
        return recepcionService.obtenerRecepcionista();
    }

    @ModelAttribute("hoyTexto")
    public String hoyTexto() {
        return recepcionService.hoyTexto();
    }

    @ModelAttribute("avisos")
    public List<AvisoVentanillaDto> avisos() {
        return recepcionService.avisos();
    }

    // ---- Panel de control ----
    @GetMapping({ "", "/" })
    public String inicio(Model model) {
        model.addAttribute("saludo", recepcionService.saludo());
        model.addAttribute("resumen", recepcionService.resumen());
        model.addAttribute("movimientos", recepcionService.movimientos());
        return "recepcion/inicio";
    }

    // ================================================================= PRÉSTAMOS
    @GetMapping("/prestamos")
    public String prestamos(@RequestParam(required = false) String lector, Model model) {
        // lector viene prellenado desde Reservas ("Entregar"). Si la página llega de una verificación
        // (datos "flash" de la redirección), no se pisa lo que ya trae.
        if (lector != null || !model.containsAttribute("lectorBuscado")) {
            model.addAttribute("lectorBuscado", lector);
        }
        return "recepcion/prestamos";
    }

    // El acceso rápido "Nuevo préstamo" del panel apunta aquí
    @GetMapping("/prestamos/nuevo")
    public String nuevoPrestamo() {
        return "redirect:/recepcion/prestamos";
    }

    /** Paso 1: se escanea o escribe al lector y al ejemplar; el resultado se muestra en una ventana emergente. */
    @PostMapping("/prestamos/verificar")
    public String verificarPrestamo(@RequestParam String lector, @RequestParam String ejemplar,
                                    RedirectAttributes redirect) {
        return mostrarVerificacionPrestamo(lector, ejemplar, redirect);
    }

    /**
     * Enviar - Redirigir - Mostrar: el resultado viaja como datos "flash" y la página se muestra con un GET.
     * Así, al recargar (F5), el navegador no pregunta "¿Confirmar reenvío del formulario?".
     */
    private String mostrarVerificacionPrestamo(String lector, String ejemplar, RedirectAttributes redirect) {
        redirect.addFlashAttribute("lectorBuscado", lector);
        redirect.addFlashAttribute("ejemplarBuscado", ejemplar);
        redirect.addFlashAttribute("verificacion", prestamoService.verificar(lector, ejemplar));
        return "redirect:/recepcion/prestamos";
    }

    /** Paso 2: confirma el préstamo. Se vuelve a verificar todo antes de guardar. */
    @PostMapping("/prestamos/confirmar")
    public String confirmarPrestamo(@RequestParam String lector, @RequestParam String ejemplar,
                                    RedirectAttributes redirect, Model model) {
        Optional<PrestamoRegistradoDto> registrado = prestamoService.registrar(lector, ejemplar);
        if (registrado.isPresent()) {
            redirect.addFlashAttribute("registrado", registrado.get());
            return "redirect:/recepcion/prestamos";     // evita que un F5 vuelva a registrar el préstamo
        }
        // Algo cambió desde que se verificó: se muestran de nuevo los controles
        return mostrarVerificacionPrestamo(lector, ejemplar, redirect);
    }

    // ============================================================== DEVOLUCIONES
    @GetMapping("/devoluciones")
    public String devoluciones() {
        return "recepcion/devoluciones";
    }

    /** Paso 1: se escanea el ejemplar; el sistema calcula multa, bloqueo, cola de espera y estante. */
    @PostMapping("/devoluciones/verificar")
    public String verificarDevolucion(@RequestParam String ejemplar, RedirectAttributes redirect) {
        return mostrarVerificacionDevolucion(ejemplar, redirect);
    }

    /** Igual que en préstamos: el resultado se muestra con un GET para que F5 no reenvíe el formulario. */
    private String mostrarVerificacionDevolucion(String ejemplar, RedirectAttributes redirect) {
        redirect.addFlashAttribute("ejemplarBuscado", ejemplar);
        redirect.addFlashAttribute("verificacion", devolucionService.verificar(ejemplar));
        return "redirect:/recepcion/devoluciones";
    }

    /** Paso 2: confirma la devolución (con la opción de marcar el ejemplar como dañado). */
    @PostMapping("/devoluciones/confirmar")
    public String confirmarDevolucion(@RequestParam String ejemplar,
                                      @RequestParam(defaultValue = "false") boolean danado,
                                      RedirectAttributes redirect, Model model) {
        Optional<DevolucionRegistradaDto> devuelto = devolucionService.registrar(ejemplar, danado);
        if (devuelto.isPresent()) {
            redirect.addFlashAttribute("devuelto", devuelto.get());
            return "redirect:/recepcion/devoluciones";   // evita que un F5 vuelva a registrar la devolución
        }
        return mostrarVerificacionDevolucion(ejemplar, redirect);
    }

    // ================================================================== RESERVAS
    @GetMapping("/reservas")
    public String reservas(@RequestParam(required = false) String q, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("resumen", reservaService.resumen());
        model.addAttribute("listas", reservaService.listas(q));
        model.addAttribute("colas", reservaService.colas(q));
        return "recepcion/reservas";
    }

    /** Reserva vencida: se cancela y el ejemplar pasa al siguiente de la cola (24 h más). */
    @PostMapping("/reservas/{id}/liberar")
    public String liberarReserva(@PathVariable Long id, RedirectAttributes redirect) {
        ReservaVentanillaService.Resultado r = reservaService.liberar(id);
        redirect.addFlashAttribute(r.ok() ? "mensaje" : "error", r.mensaje());
        return "redirect:/recepcion/reservas";
    }

    /** Cancela una reserva en cola (a pedido del lector) y sube de puesto a los que esperan detrás. */
    @PostMapping("/reservas/{id}/cancelar")
    public String cancelarReserva(@PathVariable Long id, RedirectAttributes redirect) {
        ReservaVentanillaService.Resultado r = reservaService.cancelar(id);
        redirect.addFlashAttribute(r.ok() ? "mensaje" : "error", r.mensaje());
        return "redirect:/recepcion/reservas";
    }

    // ===================================================================== MULTAS
    /** Resumen, buscador por DNI / N° de lector y lista de lectores con multas pendientes. */
    @GetMapping("/multas")
    public String multas(@RequestParam(required = false) String q, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("resumen", multaService.resumen());
        model.addAttribute("deudores", multaService.deudores());      // sección "Por cobrar hoy"
        model.addAttribute("enCurso", multaService.enCurso());        // sección "En curso" (libros aún sin devolver)
        model.addAttribute("cobradas", multaService.cobradas());      // sección "Cobradas"
        if (q != null && !q.isBlank()) {
            Optional<DetalleLectorMultaDto> detalle = multaService.buscar(q);
            model.addAttribute("detalle", detalle.orElse(null));
            model.addAttribute("sinResultado", detalle.isEmpty());
        }
        return "recepcion/multas";
    }

    /** Cobra la deuda completa del lector y lo desbloquea (si estaba bloqueado por multa). PRG: evita doble cobro con F5. */
    @PostMapping("/multas/cobrar")
    public String cobrarMulta(@RequestParam Long lectorId, @RequestParam BigDecimal monto,
                              @RequestParam(required = false) String q, RedirectAttributes redirect) {
        MultaVentanillaService.Resultado r = multaService.cobrar(lectorId, monto);
        if (r.ok()) {
            redirect.addFlashAttribute("cobro", r.cobro());
        } else {
            redirect.addFlashAttribute("error", r.mensaje());
        }
        if (q != null && !q.isBlank()) {
            redirect.addAttribute("q", q);      // vuelve a la ficha del lector, ya al día
        }
        return "redirect:/recepcion/multas";
    }

    // ===================================================================== LIBROS
    /** Catálogo con buscador y filtro por formato, más el formulario de alta. */
    @GetMapping("/libros")
    public String libros(@RequestParam(required = false) String q,
                         @RequestParam(required = false) String formato, Model model) {
        cargarLibros(model, q, formato);
        if (!model.containsAttribute("form")) {              // si viene de un error, "form" ya trae lo que se escribió
            model.addAttribute("form", new LibroFormDto());
        }
        return "recepcion/libros";
    }

    /** Alta de libro (título, ISBN, editorial, autores, páginas, portada y, si es en línea, su archivo). */
    @PostMapping("/libros")
    public String registrarLibro(@ModelAttribute("form") LibroFormDto form,
                                 @RequestParam(required = false) MultipartFile portada,
                                 @RequestParam(required = false) MultipartFile archivo,
                                 RedirectAttributes redirect, Model model) {
        InventarioVentanillaService.Resultado r =
                inventarioService.registrarLibro(form, portada, archivo);      // los archivos se guardan en disco
        if (r.ok()) {
            redirect.addFlashAttribute("mensaje", r.mensaje());
            redirect.addFlashAttribute("libroNuevo", r.libro());
            return "redirect:/recepcion/libros";       // evita que un F5 registre el libro dos veces
        }
        // Con error también se redirige: el mensaje y lo escrito viajan como datos "flash" (menos los archivos,
        // que el navegador no permite volver a rellenar). Así F5 no intenta registrar el libro otra vez.
        redirect.addFlashAttribute("error", r.mensaje());
        redirect.addFlashAttribute("form", form);
        return "redirect:/recepcion/libros";
    }

    private void cargarLibros(Model model, String q, String formato) {
        String f = (formato == null || formato.isBlank()) ? null : formato;
        model.addAttribute("q", q);
        model.addAttribute("formato", f);
        model.addAttribute("resumen", inventarioService.resumenLibros());
        model.addAttribute("libros", inventarioService.libros(q, f));
        model.addAttribute("editoriales", inventarioService.editoriales());   // de la tabla editorial
        model.addAttribute("autores", inventarioService.autores());           // de la tabla autor
        model.addAttribute("categorias", inventarioService.categorias());
    }

    // ================================================================= EJEMPLARES
    /** Copias registradas y formulario de alta. libro = preselecciona el título (viene desde Libros). */
    @GetMapping("/ejemplares")
    public String ejemplares(@RequestParam(required = false) String q,
                             @RequestParam(required = false) String estado,
                             @RequestParam(required = false) Long libro, Model model) {
        String e = (estado == null || estado.isBlank()) ? null : estado;
        model.addAttribute("q", q);
        model.addAttribute("estado", e);
        model.addAttribute("libroElegido", libro);
        model.addAttribute("resumen", inventarioService.resumenEjemplares());
        model.addAttribute("ejemplares", inventarioService.ejemplares(q, e));
        model.addAttribute("librosFisicos", inventarioService.librosFisicos());
        model.addAttribute("ubicaciones", inventarioService.ubicaciones());
        return "recepcion/ejemplares";
    }

    /** Alta de ejemplar. Siempre vuelve a la pantalla con el libro y la estantería ya elegidos para la siguiente copia. */
    @PostMapping("/ejemplares")
    public String registrarEjemplar(@RequestParam(required = false) Long libroId,
                                    @RequestParam(required = false) String codigo,
                                    @RequestParam(required = false) Long ubicacionId,
                                    RedirectAttributes redirect) {
        InventarioVentanillaService.Resultado r = inventarioService.registrarEjemplar(libroId, codigo, ubicacionId);
        if (r.ok()) {
            redirect.addFlashAttribute("mensaje", r.mensaje());
        } else {
            redirect.addFlashAttribute("error", r.mensaje());
            redirect.addFlashAttribute("codigoIntentado", codigo);
        }
        redirect.addFlashAttribute("ubicacionElegida", ubicacionId);
        if (libroId != null) {
            redirect.addAttribute("libro", libroId);
        }
        return "redirect:/recepcion/ejemplares";
    }

    // ==================================================================== LECTORES
    /** Consulta de lectores (solo lectura). ver = abre la ficha del lector en una ventana. */
    @GetMapping("/lectores")
    public String lectores(@RequestParam(required = false) String q,
                           @RequestParam(required = false) String filtro,
                           @RequestParam(required = false) Long ver, Model model) {
        String f = vacioANull(filtro);
        model.addAttribute("q", q);
        model.addAttribute("filtro", f);
        model.addAttribute("resumen", lectorConsultaService.resumen());
        model.addAttribute("lectores", lectorConsultaService.lectores(q, f));
        if (ver != null) {
            model.addAttribute("detalle", lectorConsultaService.detalle(ver).orElse(null));
        }
        return "recepcion/lectores";
    }

    // ============================================================ CONSULTAR CATÁLOGO
    /** Disponibilidad, estantería y cola de espera de cada libro (solo lectura). ver = abre el detalle del libro. */
    @GetMapping("/catalogo")
    public String catalogo(@RequestParam(required = false) String q,
                           @RequestParam(required = false) String filtro,
                           @RequestParam(required = false) Long ver, Model model) {
        String f = vacioANull(filtro);
        model.addAttribute("q", q);
        model.addAttribute("filtro", f);
        model.addAttribute("resumen", catalogoService.resumen());
        model.addAttribute("libros", catalogoService.libros(q, f));
        if (ver != null) {
            model.addAttribute("detalle", catalogoService.detalle(ver).orElse(null));
        }
        return "recepcion/catalogo";
    }

    private String vacioANull(String valor) {
        return (valor == null || valor.isBlank()) ? null : valor;
    }
}