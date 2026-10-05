package com.biblioteca.web.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByCorreo(String correo);

    Optional<Usuario> findByDni(String dni);

    Optional<Usuario> findByCodigoQr(String codigoQr);

    boolean existsByCorreo(String correo);

    boolean existsByDni(String dni);
}
