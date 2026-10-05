package com.biblioteca.web.security;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * El usuario que Spring Security guarda en la sesión.
 * Lleva el id para que los servicios sepan "quién es" sin volver a buscarlo por correo.
 * Solo guarda lo mínimo: los datos que cambian (estado, multas...) se leen de la base en cada pantalla.
 */
public class UsuarioPrincipal implements UserDetails {

    private static final long serialVersionUID = 1L;

    private final Long id;
    private final String correo;
    private final String passwordHash;
    private final String nombreCompleto;
    private final boolean activo;                          // false solo si usuario.estado = INACTIVO
    private final List<SimpleGrantedAuthority> roles;

    public UsuarioPrincipal(Long id, String correo, String passwordHash, String nombreCompleto,
                            boolean activo, List<SimpleGrantedAuthority> roles) {
        this.id = id;
        this.correo = correo;
        this.passwordHash = passwordHash;
        this.nombreCompleto = nombreCompleto;
        this.activo = activo;
        this.roles = roles;
    }

    public Long getId() {
        return id;
    }

    public String getNombreCompleto() {
        return nombreCompleto;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return roles;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return correo;
    }

    /** Un usuario BLOQUEADO sí puede entrar (para ver las alertas de su cuenta); uno INACTIVO no. */
    @Override
    public boolean isEnabled() {
        return activo;
    }
}
