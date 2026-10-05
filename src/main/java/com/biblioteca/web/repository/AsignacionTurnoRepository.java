package com.biblioteca.web.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.AsignacionTurno;

public interface AsignacionTurnoRepository extends JpaRepository<AsignacionTurno, Long> {

    List<AsignacionTurno> findByUsuarioId(Long usuarioId);
}
