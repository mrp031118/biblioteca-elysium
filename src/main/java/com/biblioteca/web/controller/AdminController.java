package com.biblioteca.web.controller;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.biblioteca.web.dto.AdminCatalogoDto.*;
import com.biblioteca.web.service.AdminCatalogoService;
import com.biblioteca.web.service.AdminDashboardService;

/**
 * Pantallas del rol Administrador (todas las rutas empiezan con /admin).
 *
 * SEGURIDAD: estas rutas solo deben abrirse con el rol ADMIN. En tu configuración de Spring Security agrega:
 *     .requestMatchers("/admin/**").hasRole("ADMIN")
 * (o, con @EnableMethodSecurity, descomenta @PreAuthorize en la clase).
 */
@Controller
@RequestMapping("/admin")
// @PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private static final DateTimeFormatter HOY = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", new Locale("es", "PE"));

    private final AdminDashboardService dashboardService;
    private final AdminCatalogoService catalogoService;

    public AdminController(AdminDashboardService dashboardService, AdminCatalogoService catalogoService) {
        this.dashboardService = dashboardService;
        this.catalogoService = catalogoService;
    }

    /** Fecha para la barra superior de todas las pantallas del administrador. */
    @ModelAttribute("hoyTexto")
    public String hoyTexto() {
        return HOY.format(LocalDate.now());
    }

    // ================================================== 1. DASHBOARD Y REPORTES
    @GetMapping({ "", "/", "/dashboard" })
    public String dashboard(Model model) {
        model.addAttribute("kpis", dashboardService.kpis());
        model.addAttribute("actividad", dashboardService.actividad());
        model.addAttribute("estado", dashboardService.estadoCatalogo());
        model.addAttribute("solicitados", dashboardService.masSolicitados(3));
        return "admin/dashboard";
    }

    @GetMapping("/reportes")
    public String reportes(Model model) {
        model.addAttribute("resumen", dashboardService.resumenReportes());
        model.addAttribute("actividad", dashboardService.actividad());
        model.addAttribute("solicitados", dashboardService.masSolicitados(4));
        model.addAttribute("secciones", dashboardService.prestamosPorSeccion());
        model.addAttribute("turnos", dashboardService.desempenoTurnos());
        model.addAttribute("recepcionistas", dashboardService.desempenoRecepcionistas());
        return "admin/reportes";
    }

    // ============================================== 2. GESTIÓN DE CATÁLOGO: LIBROS
    @GetMapping("/catalogo")
    public String catalogo(@RequestParam(required = false) String q,
                           @RequestParam(required = false) String formato, Model model) {
        cargarCatalogo(model, q, formato);
        if (!model.containsAttribute("form")) {            // si viene de un error, "form" ya trae lo escrito
            model.addAttribute("form", new LibroForm());
        }
        return "admin/catalogo";
    }

    /** Crea o edita un libro (form.id vacío = crear). Si hay un error, la ventana se reabre con lo escrito. */
    @PostMapping("/catalogo/guardar")
    public String guardarLibro(@ModelAttribute("form") LibroForm form, RedirectAttributes redirect, Model model) {
        Resultado r = catalogoService.guardarLibro(form);
        if (r.ok()) {
            redirect.addFlashAttribute("mensaje", r.mensaje());
            return "redirect:/admin/catalogo";          // evita que un F5 guarde dos veces
        }
        // Con error también se redirige (datos "flash"): así F5 no reenvía el formulario
        redirect.addFlashAttribute("error", r.mensaje());
        redirect.addFlashAttribute("form", form);
        redirect.addFlashAttribute("abrirForm", true);     // reabre la ventana del libro con lo escrito
        return "redirect:/admin/catalogo";
    }

    @PostMapping("/catalogo/{id}/eliminar")
    public String eliminarLibro(@PathVariable Long id, RedirectAttributes redirect) {
        return responder(catalogoService.eliminarLibro(id), redirect, "/admin/catalogo");
    }

    private void cargarCatalogo(Model model, String q, String formato) {
        String f = (formato == null || formato.isBlank()) ? null : formato;
        model.addAttribute("q", q);
        model.addAttribute("formato", f);
        model.addAttribute("resumen", catalogoService.resumen());
        model.addAttribute("libros", catalogoService.libros(q, f));
        model.addAttribute("editoriales", catalogoService.editoriales());
        model.addAttribute("autores", catalogoService.autores());
        model.addAttribute("categorias", catalogoService.categorias());
    }

    // =========================================================== EJEMPLARES
    /** Copias físicas: aquí se corrige un código o una estantería mal registrados, o se retira una copia. */
    @GetMapping("/ejemplares")
    public String ejemplares(@RequestParam(required = false) String q,
                             @RequestParam(required = false) String estado, Model model) {
        String e = (estado == null || estado.isBlank()) ? null : estado;
        model.addAttribute("q", q);
        model.addAttribute("estado", e);
        model.addAttribute("resumen", catalogoService.resumenEjemplares());
        model.addAttribute("ejemplares", catalogoService.ejemplares(q, e));
        model.addAttribute("ubicaciones", catalogoService.ubicaciones());
        return "admin/ejemplares";
    }

    @PostMapping("/ejemplares/guardar")
    public String guardarEjemplar(@RequestParam Long id, @RequestParam String codigo,
                                  @RequestParam(required = false) Long ubicacionId,
                                  @RequestParam(required = false) String estado, RedirectAttributes redirect) {
        return responder(catalogoService.guardarEjemplar(id, codigo, ubicacionId, estado), redirect, "/admin/ejemplares");
    }

    @PostMapping("/ejemplares/{id}/eliminar")
    public String eliminarEjemplar(@PathVariable Long id, RedirectAttributes redirect) {
        return responder(catalogoService.eliminarEjemplar(id), redirect, "/admin/ejemplares");
    }

    // ========================================================= EDITORIALES
    @GetMapping("/editoriales")
    public String editoriales(Model model) {
        model.addAttribute("editoriales", catalogoService.editoriales());
        return "admin/editoriales";
    }

    @PostMapping("/editoriales/guardar")
    public String guardarEditorial(@RequestParam(required = false) Long id, @RequestParam String nombre, RedirectAttributes redirect) {
        return responder(catalogoService.guardarEditorial(id, nombre), redirect, "/admin/editoriales");
    }

    @PostMapping("/editoriales/{id}/eliminar")
    public String eliminarEditorial(@PathVariable Long id, RedirectAttributes redirect) {
        return responder(catalogoService.eliminarEditorial(id), redirect, "/admin/editoriales");
    }

    // ============================================================ AUTORES
    @GetMapping("/autores")
    public String autores(Model model) {
        model.addAttribute("autores", catalogoService.autores());
        return "admin/autores";
    }

    @PostMapping("/autores/guardar")
    public String guardarAutor(@RequestParam(required = false) Long id, @RequestParam String nombre, RedirectAttributes redirect) {
        return responder(catalogoService.guardarAutor(id, nombre), redirect, "/admin/autores");
    }

    @PostMapping("/autores/{id}/eliminar")
    public String eliminarAutor(@PathVariable Long id, RedirectAttributes redirect) {
        return responder(catalogoService.eliminarAutor(id), redirect, "/admin/autores");
    }

    // ========================================================= UBICACIONES
    @GetMapping("/ubicaciones")
    public String ubicaciones(Model model) {
        model.addAttribute("ubicaciones", catalogoService.ubicaciones());
        model.addAttribute("secciones", catalogoService.secciones());
        return "admin/ubicaciones";
    }

    @PostMapping("/ubicaciones/guardar")
    public String guardarUbicacion(@RequestParam(required = false) Long id, @RequestParam String estanteria,
                                   @RequestParam String seccion, RedirectAttributes redirect) {
        return responder(catalogoService.guardarUbicacion(id, estanteria, seccion), redirect, "/admin/ubicaciones");
    }

    @PostMapping("/ubicaciones/{id}/eliminar")
    public String eliminarUbicacion(@PathVariable Long id, RedirectAttributes redirect) {
        return responder(catalogoService.eliminarUbicacion(id), redirect, "/admin/ubicaciones");
    }

    // ============================== Próximas fases (el menú ya tiene sus accesos)
    @GetMapping("/personal")
    public String personal(Model model) {
        return proximamente(model, "personal", "Gestión de personal", "Cuentas, roles y permisos del equipo de recepción.");
    }

    @GetMapping("/turnos")
    public String turnos(Model model) {
        return proximamente(model, "turnos", "Gestión de turnos", "Asignación de recepcionistas a los turnos de mañana y tarde.");
    }

    @GetMapping("/cuentas")
    public String cuentas(Model model) {
        return proximamente(model, "cuentas", "Supervisión de cuentas", "Revisión de lectores, bloqueos y desbloqueo de cuentas permanentes.");
    }

    private String proximamente(Model model, String activo, String titulo, String descripcion) {
        model.addAttribute("activo", activo);
        model.addAttribute("titulo", titulo);
        model.addAttribute("descripcion", descripcion);
        return "admin/proximamente";
    }

    /** Guarda el resultado como aviso verde (mensaje) o rojo (error) y vuelve a la pantalla. */
    private String responder(Resultado r, RedirectAttributes redirect, String destino) {
        redirect.addFlashAttribute(r.ok() ? "mensaje" : "error", r.mensaje());
        return "redirect:" + destino;
    }
}