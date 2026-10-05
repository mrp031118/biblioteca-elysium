package com.biblioteca.web.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Multa;

public interface MultaRepository extends JpaRepository<Multa, Long> {

    List<Multa> findByPrestamoUsuarioIdAndEstado(Long usuarioId, Multa.Estado estado);
}
