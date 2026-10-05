package com.biblioteca.web.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.biblioteca.web.service.LibroService;

@Controller
public class PublicController {
    private final LibroService libroService;

    public PublicController(LibroService libroService) {
        this.libroService = libroService;
    }

    @GetMapping("/")
    public String inicio(Model model) {
        // Paso 4: libros reales de la base de datos (hasta 4, primero los disponibles)
        model.addAttribute("destacados", libroService.destacados());
        return "public/inicio";
    }

    @GetMapping("/nosotros")
    public String nosotros() {
        return "public/nosotros";
    }

}
