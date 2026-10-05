package com.biblioteca.web.security;

import java.util.Optional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * "¿Quién inició sesión?" en una sola línea. Los servicios del Lector y de Recepción lo usarán
 * en lugar de los datos de prueba:  Long id = usuarioActual.id();
 */
@Component
public class UsuarioActual {

    public Optional<UsuarioPrincipal> principal() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a != null && a.getPrincipal() instanceof UsuarioPrincipal p) {
            return Optional.of(p);
        }
        return Optional.empty();
    }

    /** El id del usuario (usuario.id) de la sesión actual. */
    public Long id() {
        return principal().map(UsuarioPrincipal::getId)
                .orElseThrow(() -> new IllegalStateException("No hay una sesión iniciada"));
    }
}
