package com.biblioteca.web.service;

import java.util.Locale;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.RegistroDto;
import com.biblioteca.web.entity.Rol;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.RolRepository;
import com.biblioteca.web.repository.UsuarioRepository;

/** Alta de usuarios: guarda la contraseña con BCrypt, deja la cuenta ACTIVA y genera el código QR. */
@Service
public class RegistroService {

    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final PasswordEncoder encoder;

    public RegistroService(UsuarioRepository usuarios, RolRepository roles, PasswordEncoder encoder) {
        this.usuarios = usuarios;
        this.roles = roles;
        this.encoder = encoder;
    }

    public boolean dniExiste(String dni) {
        return usuarios.existsByDni(dni == null ? "" : dni.trim());
    }

    public boolean correoExiste(String correo) {
        return usuarios.existsByCorreo(normalizarCorreo(correo));
    }

    /**
     * Registro público: todo el que se registra es LECTOR.
     * Lleva su propio @Transactional porque llama a crear() desde la misma clase, y Spring no aplica
     * la transacción de un método cuando se lo llama desde dentro de su propia clase.
     */
    @Transactional
    public Usuario registrarLector(RegistroDto dto) {
        return crear(dto, Rol.Nombre.LECTOR);
    }

    /**
     * Crea el usuario con los roles indicados (el administrador crea personal con RECEPCIONISTA o ADMIN).
     * estado = ACTIVO y veces_bloqueado = 0 vienen por defecto en la entidad.
     */
    @Transactional
    public Usuario crear(RegistroDto dto, Rol.Nombre... nombresRol) {
        Usuario u = new Usuario();
        u.setNombres(dto.getNombres().trim());
        u.setApellidos(dto.getApellidos().trim());
        u.setDni(dto.getDni().trim());
        u.setCorreo(normalizarCorreo(dto.getCorreo()));
        u.setTelefono(dto.getTelefono().trim());
        u.setPasswordHash(encoder.encode(dto.getContrasena()));      // BCrypt: nunca se guarda la clave real
        for (Rol.Nombre nombre : nombresRol) {
            u.getRoles().add(rol(nombre));
        }
        u = usuarios.saveAndFlush(u);                                // aquí PostgreSQL genera el id
        u.setCodigoQr(numeroLector(u));                              // codigo_qr = N° de lector (UNIQUE)
        return u;
    }

    /** N° de lector = "BN-" + año de registro + "-" + id con 5 dígitos. Es lo que lleva el QR del carné. */
    public static String numeroLector(Usuario u) {
        return String.format("BN-%d-%05d", u.getFechaRegistro().getYear(), u.getId());
    }

    private Rol rol(Rol.Nombre nombre) {
        return roles.findAll().stream()
                .filter(r -> r.getNombre() == nombre)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Falta el rol " + nombre + " en la tabla rol"));
    }

    private static String normalizarCorreo(String correo) {
        return correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);
    }
}