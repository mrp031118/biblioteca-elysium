package com.biblioteca.web.repository;

import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.EntityGraph;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.biblioteca.web.entity.Ejemplar;

public interface EjemplarRepository extends JpaRepository<Ejemplar, Long> {

    Optional<Ejemplar> findByCodigoBarras(String codigoBarras);

    long countByLibroIdAndEstado(Long libroId, Ejemplar.Estado estado);

    // ---- Paso 4 (catálogo) ----

    /** Stock calculado: cuántos ejemplares hay por libro y estado. Cada fila: [libro_id, estado, cantidad]. */
    @Query("select e.libro.id, e.estado, count(e) from Ejemplar e group by e.libro.id, e.estado")
    List<Object[]> contarPorLibroYEstado();

    // ---- Paso 5 (Recepcionista) ----

    List<Ejemplar> findByLibroIdOrderByIdAsc(Long libroId);

    /** Se usa justo antes de prestar: pregunta a la base (no a la memoria) si la copia sigue en ese estado. */
    boolean existsByIdAndEstado(Long id, Ejemplar.Estado estado);

    long countByEstado(Ejemplar.Estado estado);

    @EntityGraph(attributePaths = { "libro", "registradoPor" })
    List<Ejemplar> findTop5ByOrderByFechaIngresoDesc();

    // ---- Inventario (Recepcionista) ----

    /** Todas las copias, la más nueva primero, con su libro, autores, estantería y quién la registró. */
    @EntityGraph(attributePaths = { "libro", "libro.autores", "ubicacion", "registradoPor" })
    List<Ejemplar> findConTodoByOrderByFechaIngresoDesc();

    @EntityGraph(attributePaths = { "libro", "libro.autores", "ubicacion", "registradoPor" })
    List<Ejemplar> findConTodoByLibroIdOrderByCodigoBarrasAsc(Long libroId);

    // ---- Catálogo del Administrador ----

    long countByLibroId(Long libroId);

    long countByUbicacionId(Long ubicacionId);

    // ---- Reportes del Administrador ----

    /** Ejemplares ingresados por cada recepcionista desde ese momento. Cada fila: [usuario_id, cantidad]. */
    @Query("select e.registradoPor.id, count(e) from Ejemplar e where e.fechaIngreso >= :desde group by e.registradoPor.id")
    List<Object[]> contarIngresosPorPersonaDesde(@Param("desde") LocalDateTime desde);

    /** Momento de ingreso de cada ejemplar desde ese momento (para agruparlos por turno). */
    @Query("select e.fechaIngreso from Ejemplar e where e.fechaIngreso >= :desde")
    List<LocalDateTime> momentosIngresoDesde(@Param("desde") LocalDateTime desde);
}
