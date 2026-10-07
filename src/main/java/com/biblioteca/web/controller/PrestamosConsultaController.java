package com.biblioteca.web.controller;

import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.biblioteca.web.dto.AvisoVentanillaDto;
import com.biblioteca.web.dto.RecepcionistaDto;
import com.biblioteca.web.service.PrestamosConsultaService;
import com.biblioteca.web.service.RecepcionService;

/**
 * Pantalla "Préstamos" de la sección Consulta: todos los préstamos de la biblioteca, con buscador y filtros.
 * Es de solo lectura; va en su propio controlador para no recargar RecepcionController.
 */
@Controller
@RequestMapping("/recepcion")
public class PrestamosConsultaController {

    private final RecepcionService recepcionService;
    private final PrestamosConsultaService consulta;

    public PrestamosConsultaController(RecepcionService recepcionService, PrestamosConsultaService consulta) {
        this.recepcionService = recepcionService;
        this.consulta = consulta;
    }

    // ---- Lo que necesitan el menú y la barra superior (igual que en RecepcionController) ----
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

    /** filtro: ABIERTOS (por defecto) | VENCIDOS | POR_VENCER | DEVUELTOS | TODOS. q busca por lector o por libro. */
    @GetMapping("/prestamos/lista")
    public String lista(@RequestParam(required = false) String q,
                        @RequestParam(required = false) String filtro, Model model) {
        String f = filtro == null || filtro.isBlank() ? "ABIERTOS" : filtro;
        model.addAttribute("q", q);
        model.addAttribute("filtro", f);
        model.addAttribute("resumen", consulta.resumen());
        model.addAttribute("prestamos", consulta.lista(q, f));
        return "recepcion/prestamos-lista";
    }
}
