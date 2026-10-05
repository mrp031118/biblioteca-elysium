package com.biblioteca.web.repository;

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
}
