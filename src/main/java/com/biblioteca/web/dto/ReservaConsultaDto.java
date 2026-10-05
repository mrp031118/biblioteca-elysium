package com.biblioteca.web.dto;

/** Reserva en curso de un lector. estado: EN_COLA | DISPONIBLE (venceTexto solo cuando está disponible). */
public record ReservaConsultaDto(String titulo, String autor, String estado, int posicion, String venceTexto) {
}