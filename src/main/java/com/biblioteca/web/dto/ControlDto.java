package com.biblioteca.web.dto;

/**
 * Una revisión de las reglas de negocio.
 * tipo: OK (cumple), ERROR (impide el préstamo) o AVISO (se puede continuar, pero hay que tenerlo en cuenta).
 */
public record ControlDto(String tipo, String texto) {

    public static ControlDto ok(String texto) {
        return new ControlDto("OK", texto);
    }

    public static ControlDto error(String texto) {
        return new ControlDto("ERROR", texto);
    }

    public static ControlDto aviso(String texto) {
        return new ControlDto("AVISO", texto);
    }
}