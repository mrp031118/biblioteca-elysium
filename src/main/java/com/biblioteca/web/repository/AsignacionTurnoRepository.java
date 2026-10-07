package com.biblioteca.web.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.AsignacionTurno;

public interface AsignacionTurnoRepository extends JpaRepository<AsignacionTurno, Long> {

    List<AsignacionTurno> findByUsuarioId(Long usuarioId);

    // ---- Paso 5 (Recepcionista) ----

    /** Los turnos de una recepcionista en un día de la semana, con el turno (horas) ya cargado. */
    @EntityGraph(attributePaths = { "turno" })
    List<AsignacionTurno> findConTurnoByUsuarioIdAndDiaSemana(Long usuarioId, AsignacionTurno.Dia diaSemana);

    // ---- Control de acceso por turno ----

    /** Todas las asignaciones de una recepcionista (cualquier día), con el turno (horas) ya cargado. */
    @EntityGraph(attributePaths = { "turno" })
    List<AsignacionTurno> findConTurnoByUsuarioId(Long usuarioId);
}
