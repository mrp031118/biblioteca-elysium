package com.biblioteca.web.controller;

import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.biblioteca.web.dto.LibroDto;
import com.biblioteca.web.service.LibroService;

@Controller
public class PublicController {
    private final LibroService libroService;

    public PublicController(LibroService libroService) {
        this.libroService = libroService;
    }

    @GetMapping("/")
    public String inicio(Model model) {
        // DATOS DE PRUEBA: luego se reemplazan por los libros reales de la base de
        // datos
        model.addAttribute("destacados", List.of(
                new LibroDto(1L, "Cien años de soledad", "Gabriel García Márquez", "Literatura", 1967, 3, "teal"),
                new LibroDto(2L, "La ciudad y los perros", "Mario Vargas Llosa", "Literatura", 1963, 0, "ocre"),
                new LibroDto(3L, "Historia de América Latina", "Tulio Halperín Donghi", "Historia", 1998, 6, "mostaza"),
                new LibroDto(4L, "El laberinto de la soledad", "Octavio Paz", "Ensayo", 1950, 2, "azul")));
        return "public/inicio";
    }

    @GetMapping("/nosotros")
    public String nosotros() {
        return "public/nosotros";
    }

}
