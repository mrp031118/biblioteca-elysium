package com.biblioteca.web.dto;

/** Fila de la tabla de ejemplares. estado: DISPONIBLE | PRESTADO | DANADO. */
public record EjemplarRecepcionDto(Long id, String codigo, String libro, String autores, String ubicacion,
                                   String estado, String registradoPor, String ingresoTexto) {
}