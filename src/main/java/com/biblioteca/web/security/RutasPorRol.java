package com.biblioteca.web.security;

import org.springframework.security.core.Authentication;

/** A qué espacio entra cada rol. Si tiene varios, gana el de mayor nivel (ADMIN > RECEPCIONISTA > LECTOR). */
public final class RutasPorRol {

    private RutasPorRol() {
    }

    public static String inicio(Authentication autenticacion) {
        if (autenticacion == null) {
            return "/login";
        }
        if (tiene(autenticacion, "ROLE_ADMIN")) {
            return "/admin";
        }
        if (tiene(autenticacion, "ROLE_RECEPCIONISTA")) {
            return "/recepcion";
        }
        if (tiene(autenticacion, "ROLE_LECTOR")) {
            return "/lector";
        }
        return "/";
    }

    private static boolean tiene(Authentication autenticacion, String rol) {
        return autenticacion.getAuthorities().stream().anyMatch(a -> rol.equals(a.getAuthority()));
    }
}
