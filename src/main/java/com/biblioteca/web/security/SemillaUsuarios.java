package com.biblioteca.web.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.biblioteca.web.dto.RegistroDto;
import com.biblioteca.web.entity.Rol;
import com.biblioteca.web.repository.UsuarioRepository;
import com.biblioteca.web.service.RegistroService;

/**
 * Crea las primeras cuentas (tu script dice que el administrador se crea desde la aplicación,
 * para que su clave quede con BCrypt). Solo corre si  app.semilla.activa=true  y no repite cuentas que ya existen.
 * Cuando ya las tengas, pon app.semilla.activa=false.
 */
@Component
public class SemillaUsuarios implements CommandLineRunner {

    private final RegistroService registro;
    private final UsuarioRepository usuarios;
    private final boolean activa;
    private final String clave;

    public SemillaUsuarios(RegistroService registro, UsuarioRepository usuarios,
                           @Value("${app.semilla.activa:false}") boolean activa,
                           @Value("${app.semilla.clave:}") String clave) {
        this.registro = registro;
        this.usuarios = usuarios;
        this.activa = activa;
        this.clave = clave;
    }

    @Override
    public void run(String... args) {
        if (!activa || clave.isBlank()) {
            return;
        }
        crear("Administrador", "Principal", "10000001", "900000001", "admin@biblioteca.pe", Rol.Nombre.ADMIN);
        crear("Ana", "Castillo", "10000002", "900000002", "ana.castillo@biblioteca.pe", Rol.Nombre.RECEPCIONISTA);
        crear("María", "González", "70123456", "987654321", "maria.gonzalez@correo.com", Rol.Nombre.LECTOR);
    }

    private void crear(String nombres, String apellidos, String dni, String telefono, String correo, Rol.Nombre rol) {
        if (usuarios.existsByCorreo(correo) || usuarios.existsByDni(dni)) {
            return;
        }
        RegistroDto dto = new RegistroDto();
        dto.setNombres(nombres);
        dto.setApellidos(apellidos);
        dto.setDni(dni);
        dto.setTelefono(telefono);
        dto.setCorreo(correo);
        dto.setContrasena(clave);
        registro.crear(dto, rol);
        System.out.println(">>> SEMILLA: creado " + rol + " " + correo);
    }
}
