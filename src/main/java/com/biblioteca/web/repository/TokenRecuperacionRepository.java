package com.biblioteca.web.repository;

import java.util.List;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.TokenRecuperacion;

public interface TokenRecuperacionRepository extends JpaRepository<TokenRecuperacion, Long> {

    Optional<TokenRecuperacion> findByToken(String token);

    /** Los enlaces de un usuario que todavía no se usaron (al pedir uno nuevo, los anteriores se anulan). */
    List<TokenRecuperacion> findByUsuarioIdAndUsadoFalse(Long usuarioId);
}
