package com.biblioteca.web.dto;

/** Las cifras de arriba de la pantalla de Reservas. */
public record ResumenReservasDto(
        int porRecoger,
        int vencenHoy,
        int vencidas,
        int enCola) {
}