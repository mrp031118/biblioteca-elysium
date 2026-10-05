package com.biblioteca.web.controller;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.biblioteca.web.dto.HistorialLecturaDto;
import com.biblioteca.web.dto.LectorDto;
import com.biblioteca.web.dto.LibroDigitalDto;
import com.biblioteca.web.dto.MultaLectorDto;
import com.biblioteca.web.dto.PrestamoLectorDto;
import com.biblioteca.web.dto.ReservaLectorDto;
import com.biblioteca.web.service.LectorService;
import com.biblioteca.web.service.QrService;

/** Pantallas del rol Lector (todas las rutas empiezan con /lector). */
@Controller
@RequestMapping("/lector")
public class LectorController {

    private final LectorService lectorService;
    private final QrService qrService;

    public LectorController(LectorService lectorService, QrService qrService) {
        this.lectorService = lectorService;
        this.qrService = qrService;
    }

    // ---- Datos que necesitan TODAS las pantallas del lector (menú lateral y barra
    // superior) ----
    @ModelAttribute("lector")
    public LectorDto lector() {
        return lectorService.obtenerLector();
    }

    @ModelAttribute("hoyTexto")
    public String hoyTexto() {
        return lectorService.hoyTexto();
    }

    @ModelAttribute("avisos")
    public List<String> avisos() {
        return lectorService.avisos(lectorService.prestamosActivos(), lectorService.reservas());
    }

    // ---- Vista general ----
    @GetMapping({ "", "/" })
    public String inicio(Model model) {
        List<PrestamoLectorDto> prestamos = lectorService.prestamosActivos();
        List<ReservaLectorDto> reservas = lectorService.reservas();
        BigDecimal multas = lectorService.multasPendientes(prestamos);

        model.addAttribute("saludo", lectorService.saludo());
        model.addAttribute("prestamos", prestamos);
        model.addAttribute("reservas", reservas);
        model.addAttribute("totalFavoritos", lectorService.totalFavoritos());
        model.addAttribute("multasPendientes", multas);
        model.addAttribute("maxPrestamos", LectorService.MAX_PRESTAMOS);
        return "lector/inicio";
    }

    // ---- Mis préstamos ----
    @GetMapping("/prestamos")
    public String prestamos(Model model) {
        List<PrestamoLectorDto> activos = lectorService.prestamosActivos();

        model.addAttribute("prestamos", activos);
        model.addAttribute("proximo", lectorService.proximaDevolucion(activos));
        model.addAttribute("historial", lectorService.historialPrestamos());
        model.addAttribute("librosLeidos", lectorService.librosLeidos());
        model.addAttribute("multasPendientes", lectorService.multasPendientes(activos));
        model.addAttribute("maxPrestamos", LectorService.MAX_PRESTAMOS);
        return "lector/prestamos";
    }

    // ---- Imagen del código QR del carné ----
    @GetMapping(value = "/carnet/qr", produces = MediaType.IMAGE_PNG_VALUE)
    @ResponseBody
    public byte[] qr() {
        return qrService.generarPng(lectorService.obtenerLector().codigoQr(), 300);
    }

    // ---- Mis reservas ----
    @GetMapping("/reservas")
    public String reservas(Model model) {
        model.addAttribute("reservas", lectorService.reservas());
        model.addAttribute("historialReservas", lectorService.historialReservas());
        return "lector/reservas";
    }

    @PostMapping("/reservas/{id}/cancelar")
    public String cancelarReserva(@PathVariable Long id, RedirectAttributes flash) {
        lectorService.cancelarReserva(id);
        flash.addFlashAttribute("mensaje", "Tu reserva fue cancelada.");
        return "redirect:/lector/reservas";
    }

    // ---- Mis multas ----
    @GetMapping("/multas")
    public String multas(Model model) {
        List<MultaLectorDto> multas = lectorService.multas();

        model.addAttribute("multas", multas);
        model.addAttribute("totalPendiente", lectorService.totalPendiente(multas));
        model.addAttribute("totalPagado", lectorService.totalPagado(multas));
        return "lector/multas";
    }

    // ---- Mis favoritos ----
    @GetMapping("/favoritos")
    public String favoritos(Model model) {
        model.addAttribute("libros", lectorService.favoritos());
        return "lector/favoritos";
    }

    @PostMapping("/favoritos/{libroId}/quitar")
    public String quitarFavorito(@PathVariable Long libroId, RedirectAttributes flash) {
        lectorService.quitarFavorito(libroId);
        flash.addFlashAttribute("mensaje", "Quitamos el libro de tus favoritos.");
        return "redirect:/lector/favoritos";
    }

    // ---- Historial de lectura ----
    @GetMapping("/historial")
    public String historial(@RequestParam(defaultValue = "TODOS") String formato, Model model) {
        List<HistorialLecturaDto> todas = lectorService.historialLectura("TODOS");

        model.addAttribute("lecturas", lectorService.historialLectura(formato));
        model.addAttribute("formato", formato);
        model.addAttribute("totalLibros", todas.size());
        model.addAttribute("totalConsultas", lectorService.totalConsultas(todas));
        model.addAttribute("ultima", todas.isEmpty() ? null : todas.get(0));
        return "lector/historial";
    }

    @PostMapping("/historial/borrar")
    public String borrarHistorial(RedirectAttributes flash) {
        lectorService.borrarHistorialLectura();
        flash.addFlashAttribute("mensaje", "Borramos tu historial de lectura.");
        return "redirect:/lector/historial";
    }

    // ---- Explorar catálogo (dentro del espacio del lector) ----
    @GetMapping("/catalogo")
    public String catalogo(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "Todos") String categoria,
            Model model) {
        model.addAttribute("libros", lectorService.catalogo(q, categoria));
        model.addAttribute("categorias", lectorService.categoriasCatalogo());
        model.addAttribute("q", q);
        model.addAttribute("categoria", categoria);
        model.addAttribute("favIds", lectorService.idsFavoritos());
        model.addAttribute("totales", lectorService.totalesEjemplares()); // NUEVO: para "3 de 8 ejemplares"
        return "lector/catalogo";
    }

    // Corazón / botón "Guardar": agrega o quita de favoritos y vuelve a la misma
    // búsqueda
    @PostMapping("/favoritos/{libroId}/alternar")
    public String alternarFavorito(@PathVariable Long libroId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "Todos") String categoria,
            RedirectAttributes flash) {
        boolean agregado = lectorService.alternarFavorito(libroId);
        flash.addFlashAttribute("mensaje", agregado ? "Guardamos el libro en tus favoritos."
                : "Quitamos el libro de tus favoritos.");
        return volverAlCatalogo(q, categoria, flash);
    }

    // NUEVO: botón "Reservar ejemplar" del detalle del libro
    @PostMapping("/catalogo/{libroId}/reservar")
    public String reservarLibro(@PathVariable Long libroId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "Todos") String categoria,
            RedirectAttributes flash) {
        LectorService.ResultadoReserva resultado = lectorService.reservarLibro(libroId);
        flash.addFlashAttribute(resultado.ok() ? "mensaje" : "error", resultado.mensaje());
        return volverAlCatalogo(q, categoria, flash);
    }

    private String volverAlCatalogo(String q, String categoria, RedirectAttributes flash) {
        if (q != null && !q.isBlank()) {
            flash.addAttribute("q", q);
        }
        flash.addAttribute("categoria", categoria);
        return "redirect:/lector/catalogo";
    }

    // ---- Biblioteca digital ----
    @GetMapping("/biblioteca-digital")
    public String bibliotecaDigital(@RequestParam(required = false) String q,
                                    @RequestParam(defaultValue = "Todos") String categoria,
                                    Model model) {
        model.addAttribute("libros", lectorService.bibliotecaDigital(q, categoria));
        model.addAttribute("categorias", lectorService.categoriasDigital());   // Paso 4: filtros propios de los libros en línea
        model.addAttribute("seguir", lectorService.seguirLeyendo());
        model.addAttribute("q", q);
        model.addAttribute("categoria", categoria);
        return "lector/biblioteca-digital";
    }
 
    // Abrir un libro en línea: registra la consulta en el historial y muestra el visor
    @GetMapping("/biblioteca-digital/{id}")
    public String leerLibro(@PathVariable Long id, Model model) {
        LibroDigitalDto libro = lectorService.libroDigital(id);
        if (libro == null) {
            return "redirect:/lector/biblioteca-digital";
        }
        lectorService.registrarConsulta(id);
        model.addAttribute("libro", libro);
        return "lector/leer";
    }

}
