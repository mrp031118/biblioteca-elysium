package com.biblioteca.web.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.biblioteca.web.dto.FiltroCatalogoDto;
import com.biblioteca.web.service.LibroService;

@Controller 
public class CatalogoController {
    
    private final LibroService libroService;
 
    public CatalogoController(LibroService libroService) {
        this.libroService = libroService;
    }
 
    @GetMapping("/catalogo")
    public String catalogo(FiltroCatalogoDto filtro, Model model) {
        model.addAttribute("libros", libroService.buscar(filtro.q(), filtro.categoria()));
        model.addAttribute("categorias", libroService.categorias());
        model.addAttribute("filtro", filtro);
        return "public/catalogo";
    }
    
}
