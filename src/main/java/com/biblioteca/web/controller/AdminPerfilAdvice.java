package com.biblioteca.web.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.biblioteca.web.security.UsuarioActual;
import com.biblioteca.web.security.UsuarioPrincipal;

/**
 * Datos del administrador que inició sesión, para el menú y la barra superior de TODAS las pantallas de /admin
 * (nombre, iniciales y roles). Va aparte para no tocar AdminController.
 */
@ControllerAdvice(assignableTypes = AdminController.class)
public class AdminPerfilAdvice {

    /** roles: los espacios a los que puede entrar, para el selector "Espacio de trabajo". */
    public record Perfil(String nombreCompleto, String iniciales, List<String> roles) {
    }

    private final UsuarioActual usuarioActual;

    public AdminPerfilAdvice(UsuarioActual usuarioActual) {
        this.usuarioActual = usuarioActual;
    }

    @ModelAttribute("adminPerfil")
    public Perfil adminPerfil() {
        UsuarioPrincipal yo = usuarioActual.principal().orElse(null);
        if (yo == null) {
            return new Perfil("Administración", "AD", List.of("Admin"));
        }
        Set<String> suyos = yo.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
        List<String> roles = new ArrayList<>();
        if (suyos.contains("ROLE_ADMIN")) {
            roles.add("Admin");
        }
        if (suyos.contains("ROLE_RECEPCIONISTA")) {
            roles.add("Recepcionista");
        }
        if (suyos.contains("ROLE_LECTOR")) {
            roles.add("Lector");
        }
        return new Perfil(yo.getNombreCompleto(), iniciales(yo.getNombreCompleto()), roles);
    }

    /** "Administrador Principal" -> "AP" (primera letra del primer y del último nombre). */
    private static String iniciales(String nombre) {
        String[] partes = nombre == null ? new String[0] : nombre.trim().split("\\s+");
        if (partes.length == 0 || partes[0].isEmpty()) {
            return "AD";
        }
        String a = partes[0].substring(0, 1);
        String b = partes.length > 1 ? partes[partes.length - 1].substring(0, 1) : "";
        return (a + b).toUpperCase(Locale.ROOT);
    }
}
