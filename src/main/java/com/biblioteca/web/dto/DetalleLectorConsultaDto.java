package com.biblioteca.web.dto;

import java.util.List;

public record DetalleLectorConsultaDto(LectorConsultaDto lector, List<PrestamoConsultaDto> prestamos,
                                       List<ReservaConsultaDto> reservas) {
}