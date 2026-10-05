package com.biblioteca.web.security;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.UsuarioRepository;

/** Spring Security llama a esta clase al iniciar sesión: busca al usuario por correo y lee sus roles (usuario_rol). */
@Service
public class UsuarioDetallesService implements UserDetailsService {

    private final UsuarioRepository usuarios;

    public UsuarioDetallesService(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String correo) throws UsernameNotFoundException {
        String clave = correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);
        Usuario u = usuarios.findByCorreo(clave)
                .orElseThrow(() -> new UsernameNotFoundException("No existe un usuario con ese correo"));

        List<SimpleGrantedAuthority> roles = new ArrayList<>();
        u.getRoles().forEach(r -> roles.add(new SimpleGrantedAuthority("ROLE_" + r.getNombre().name())));

        return new UsuarioPrincipal(u.getId(), u.getCorreo(), u.getPasswordHash(),
                u.getNombres() + " " + u.getApellidos(),
                u.getEstado() != Usuario.Estado.INACTIVO, roles);
    }
}
