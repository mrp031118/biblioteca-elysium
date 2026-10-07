package com.biblioteca.web.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.biblioteca.web.entity.Reserva;

public interface ReservaRepository extends JpaRepository<Reserva, Long> {

    List<Reserva> findByUsuarioIdAndEstadoIn(Long usuarioId, Collection<Reserva.Estado> estados);

    List<Reserva> findByLibroIdAndEstadoOrderByPosicionAsc(Long libroId, Reserva.Estado estado);

    // ---- Paso 4 (Lector) ----

    /** Reservas del lector con el libro y sus autores ya cargados. */
    @EntityGraph(attributePaths = { "libro", "libro.autores" })
    List<Reserva> findConLibroByUsuarioIdAndEstadoIn(Long usuarioId, Collection<Reserva.Estado> estados);

    /** La reserva solo si es de ese usuario (nadie cancela reservas ajenas). */
    Optional<Reserva> findByIdAndUsuarioId(Long id, Long usuarioId);

    boolean existsByUsuarioIdAndLibroIdAndEstadoIn(Long usuarioId, Long libroId, Collection<Reserva.Estado> estados);

    long countByLibroIdAndEstado(Long libroId, Reserva.Estado estado);

    /** Cuántas reservas hay en un estado, por libro. Cada fila: [libro_id, cantidad]. */
    @Query("select r.libro.id, count(r) from Reserva r where r.estado = :estado group by r.libro.id")
    List<Object[]> contarPorLibro(@Param("estado") Reserva.Estado estado);

    // ---- Paso 5 (Recepcionista) ----

    /** La reserva en curso de ese lector para ese título (el índice único garantiza que hay una como máximo). */
    Optional<Reserva> findByUsuarioIdAndLibroIdAndEstadoIn(Long usuarioId, Long libroId,
                                                           Collection<Reserva.Estado> estados);

    long countByEstado(Reserva.Estado estado);

    long countByEstadoAndFechaVenceBetween(Reserva.Estado estado, LocalDateTime desde, LocalDateTime hasta);

    // ---- Paso 6 (Reservas en ventanilla y tareas programadas) ----

    /** Todas las reservas en un estado, con el lector, el libro y sus autores ya cargados. */
    @EntityGraph(attributePaths = { "usuario", "libro", "libro.autores" })
    List<Reserva> findConTodoByEstado(Reserva.Estado estado);

    /** Reservas listas para recoger cuyo plazo de 24 h ya pasó. */
    List<Reserva> findByEstadoAndFechaVenceBefore(Reserva.Estado estado, LocalDateTime momento);

    /** Pregunta a la base (no a la memoria) si la reserva sigue en alguno de esos estados. */
    boolean existsByIdAndEstadoIn(Long id, Collection<Reserva.Estado> estados);

    // ---- Catálogo del Administrador ----

    long countByLibroId(Long libroId);
}
