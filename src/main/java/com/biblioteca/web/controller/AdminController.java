package com.biblioteca.web.controller;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.biblioteca.web.dto.AdminCatalogoDto.*;
import com.biblioteca.web.dto.AdminEquipoDto.PersonaForm;
import com.biblioteca.web.entity.AsignacionTurno;
import com.biblioteca.web.service.AdminCatalogoService;
import com.biblioteca.web.service.AdminCuentasService;
import com.biblioteca.web.service.AdminDashboardService;
import com.biblioteca.web.service.AdminPersonalService;

/**
 * Pantallas del rol Administrador (todas las rutas empiezan con /admin).
 *
 * SEGURIDAD: SeguridadConfig solo deja entrar a /admin/** con el rol ADMIN.
 */
@Controller
@RequestMapping("/admin")
public class AdminController {

    private static final DateTimeFormatter HOY = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", new Locale("es", "PE"));

    private final AdminDashboardService dashboardService;
    private final AdminCatalogoService catalogoService;
    private final AdminPersonalService personalService;
    private final AdminCuentasService cuentasService;

    public AdminController(AdminDashboardService dashboardService, AdminCatalogoService catalogoService,
                           AdminPersonalService personalService, AdminCuentasService cuentasService) {
        this.dashboardService = dashboardService;
        this.catalogoService = catalogoService;
        this.personalService = personalService;
        this.cuentasService = cuentasService;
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

    /** periodo: mes (por defecto), anio o todo. Aplica al ranking, a las secciones y al desempeño del personal. */
    @GetMapping("/reportes")
    public String reportes(@RequestParam(required = false) String periodo, Model model) {
        String p = AdminDashboardService.periodo(periodo);
        model.addAttribute("periodo", p);
        model.addAttribute("periodoTexto", AdminDashboardService.periodoTexto(p));
        model.addAttribute("resumen", dashboardService.resumenReportes());
        model.addAttribute("actividad", dashboardService.actividad());
        model.addAttribute("solicitados", dashboardService.masSolicitados(5, p));
        model.addAttribute("secciones", dashboardService.prestamosPorSeccion(p));
        model.addAttribute("turnos", dashboardService.desempenoTurnos(p));
        model.addAttribute("recepcionistas", dashboardService.desempenoRecepcionistas(p));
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

    // =================================================== 3. GESTIÓN DE PERSONAL
    @GetMapping("/personal")
    public String personal(@RequestParam(required = false) String q, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("resumen", personalService.resumenPersonal());
        model.addAttribute("personas", personalService.personal(q));
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new PersonaForm());
        }
        return "admin/personal";
    }

    /** Crea o edita (form.id vacío = crear). Si hay un error, la ventana se reabre con lo escrito (sin la contraseña). */
    @PostMapping("/personal/guardar")
    public String guardarPersona(@ModelAttribute("form") PersonaForm form, RedirectAttributes redirect) {
        Resultado r = personalService.guardarPersona(form);
        if (r.ok()) {
            redirect.addFlashAttribute("mensaje", r.mensaje());
            return "redirect:/admin/personal";
        }
        form.setContrasena(null);                          // la contraseña nunca vuelve a la página
        redirect.addFlashAttribute("error", r.mensaje());
        redirect.addFlashAttribute("form", form);
        redirect.addFlashAttribute("abrirForm", true);
        return "redirect:/admin/personal";
    }

    @PostMapping("/personal/{id}/estado")
    public String cambiarEstadoPersona(@PathVariable Long id, RedirectAttributes redirect) {
        return responder(personalService.cambiarEstadoPersona(id), redirect, "/admin/personal");
    }

    // ===================================================== 4. GESTIÓN DE TURNOS
    @GetMapping("/turnos")
    public String turnos(Model model) {
        model.addAttribute("turnos", personalService.turnos());
        model.addAttribute("horarios", personalService.horarios());
        model.addAttribute("dias", personalService.diasSemana());
        return "admin/turnos";
    }

    @PostMapping("/turnos/guardar")
    public String guardarTurno(@RequestParam(required = false) Long id, @RequestParam String nombre,
                               @RequestParam String inicio, @RequestParam String fin, RedirectAttributes redirect) {
        return responder(personalService.guardarTurno(id, nombre, inicio, fin), redirect, "/admin/turnos");
    }

    @PostMapping("/turnos/{id}/eliminar")
    public String eliminarTurno(@PathVariable Long id, RedirectAttributes redirect) {
        return responder(personalService.eliminarTurno(id), redirect, "/admin/turnos");
    }

    /**
     * Horario semanal de una recepcionista. Llegan casillas con el nombre del día en minúsculas
     * (lunes=1&lunes=2&martes=1...): cada valor es el id de un turno.
     */
    @PostMapping("/turnos/horario")
    public String guardarHorario(@RequestParam Long id, @RequestParam MultiValueMap<String, String> params,
                                 RedirectAttributes redirect) {
        Map<AsignacionTurno.Dia, Set<Long>> elegidos = new EnumMap<>(AsignacionTurno.Dia.class);
        for (AsignacionTurno.Dia d : AsignacionTurno.Dia.values()) {
            Set<Long> ids = new LinkedHashSet<>();
            List<String> valores = params.get(d.name().toLowerCase(Locale.ROOT));
            if (valores != null) {
                for (String v : valores) {
                    try {
                        ids.add(Long.valueOf(v.trim()));
                    } catch (NumberFormatException e) {
                        // valor extraño: se ignora
                    }
                }
            }
            elegidos.put(d, ids);
        }
        return responder(personalService.guardarHorario(id, elegidos), redirect, "/admin/turnos");
    }

    // ================================================ 5. SUPERVISIÓN DE CUENTAS
    @GetMapping("/cuentas")
    public String cuentas(@RequestParam(required = false) String q,
                          @RequestParam(required = false) String estado, Model model) {
        String e = (estado == null || estado.isBlank()) ? null : estado;
        model.addAttribute("q", q);
        model.addAttribute("estado", e);
        model.addAttribute("resumen", cuentasService.resumen());
        model.addAttribute("cuentas", cuentasService.cuentas(q, e));
        return "admin/cuentas";
    }

    @PostMapping("/cuentas/{id}/desbloquear")
    public String desbloquear(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean perdonar,
                              RedirectAttributes redirect) {
        return responder(cuentasService.desbloquear(id, perdonar), redirect, "/admin/cuentas");
    }

    @PostMapping("/cuentas/{id}/bloquear")
    public String bloquear(@PathVariable Long id, RedirectAttributes redirect) {
        return responder(cuentasService.bloquear(id), redirect, "/admin/cuentas");
    }

    @PostMapping("/cuentas/{id}/activacion")
    public String cambiarActivacion(@PathVariable Long id, RedirectAttributes redirect) {
        return responder(cuentasService.cambiarActivacion(id), redirect, "/admin/cuentas");
    }

    /** Guarda el resultado como aviso verde (mensaje) o rojo (error) y vuelve a la pantalla. */
    private String responder(Resultado r, RedirectAttributes redirect, String destino) {
        redirect.addFlashAttribute(r.ok() ? "mensaje" : "error", r.mensaje());
        return "redirect:" + destino;
    }
}