package com.biblioteca.web.dto;

/**
 * Un libro que el lector consultó (tabla historial_lectura, agrupada por libro).
 * formato: FISICO o EN_LINEA (libro.formato).
 * ultimaConsultaTexto: MAX(fecha_consulta). veces: COUNT(*) de consultas de ese libro.
 */
public record HistorialLecturaDto(
        Long libroId,
        String titulo,
        String autor,
        String portada,
        String formato,
        String ultimaConsultaTexto,
        int veces,
        String imagen) {     // foto real de la portada (libro.portada_url)
}
