package com.biblioteca.web.repository;

import java.util.Optional;

import java.util.List;


import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Turno;

public interface TurnoRepository extends JpaRepository<Turno, Long> {

    /** Los turnos ordenados por hora de inicio (mañana antes que tarde). */
    List<Turno> findAllByOrderByHoraInicioAsc();

    Optional<Turno> findByNombreIgnoreCase(String nombre);
}
