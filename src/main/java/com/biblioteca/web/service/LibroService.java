package com.biblioteca.web.service;

import java.text.Normalizer;
import java.util.List;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.LibroDto;

@Service
public class LibroService {
    private static final List<String> CATEGORIAS = List.of(
            "Todos", "Literatura", "Historia", "Ensayo", "Educación");
 
    // DATOS DE PRUEBA: luego se reemplazan por los libros reales de la base de datos
    private final List<LibroDto> libros = List.of(
            new LibroDto(1L, "Cien años de soledad", "Gabriel García Márquez", "Literatura", 1967, 3, "teal"),
            new LibroDto(2L, "La ciudad y los perros", "Mario Vargas Llosa", "Literatura", 1963, 0, "ocre"),
            new LibroDto(3L, "Historia de América Latina", "Tulio Halperín Donghi", "Historia", 1998, 6, "mostaza"),
            new LibroDto(4L, "El laberinto de la soledad", "Octavio Paz", "Ensayo", 1950, 2, "azul"),
            new LibroDto(5L, "Rayuela", "Julio Cortázar", "Literatura", 1963, 4, "arena"),
            new LibroDto(6L, "Las venas abiertas de América Latina", "Eduardo Galeano", "Historia", 1971, 1, "rojo"),
            new LibroDto(7L, "La casa de los espíritus", "Isabel Allende", "Literatura", 1982, 5, "verde"),
            new LibroDto(8L, "Pedagogía del oprimido", "Paulo Freire", "Educación", 1968, 0, "pizarra"));
 
    public List<String> categorias() {
        return CATEGORIAS;
    }
 
    /** Los primeros 4 libros, para la página de inicio. */
    public List<LibroDto> destacados() {
        return libros.subList(0, 4);
    }
 
    /** Filtra por categoría y por texto (título, autor o categoría), sin importar tildes ni mayúsculas. */
    public List<LibroDto> buscar(String texto, String categoria) {
        String consulta = normalizar(texto);
        boolean todas = categoria == null || categoria.isBlank() || categoria.equalsIgnoreCase("Todos");
 
        return libros.stream()
                .filter(l -> todas || l.categoria().equalsIgnoreCase(categoria))
                .filter(l -> consulta.isEmpty()
                        || normalizar(l.titulo() + " " + l.autor() + " " + l.categoria()).contains(consulta))
                .toList();
    }
 
    private String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase();
    }
}
