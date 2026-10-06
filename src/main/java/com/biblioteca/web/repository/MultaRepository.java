package com.biblioteca.web.repository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Multa;

public interface MultaRepository extends JpaRepository<Multa, Long> {

    List<Multa> findByPrestamoUsuarioIdAndEstado(Long usuarioId, Multa.Estado estado);

    // ---- Paso 4 (Lector) ----

    /** Todas las multas del lector, con el préstamo, el libro y los autores ya cargados. */
    @EntityGraph(attributePaths = { "prestamo", "prestamo.ejemplar", "prestamo.ejemplar.libro",
            "prestamo.ejemplar.libro.autores" })
    List<Multa> findConLibroByPrestamoUsuarioId(Long usuarioId);

    // ---- Paso 5 (Recepcionista) ----

    Optional<Multa> findByPrestamoId(Long prestamoId);

    List<Multa> findByEstado(Multa.Estado estado);

    @EntityGraph(attributePaths = { "cobradoPor", "prestamo", "prestamo.usuario" })
    List<Multa> findTop5ByEstadoOrderByCobradoEnDesc(Multa.Estado estado);

    // ---- Paso 6 (Multas en ventanilla) ----

    /** Todas las multas en un estado, con el préstamo y el lector ya cargados (lista de deudores). */
    @EntityGraph(attributePaths = { "prestamo", "prestamo.usuario" })
    List<Multa> findConLectorByEstado(Multa.Estado estado);

    /** Lo que cobró una recepcionista en un rango de tiempo ("Recaudado hoy"). */
    List<Multa> findByEstadoAndCobradoPorIdAndCobradoEnBetween(Multa.Estado estado, Long cobradoPorId,
                                                                LocalDateTime desde, LocalDateTime hasta);

    // ---- Pantalla de multas por secciones ----

    /** Las últimas multas cobradas, con el lector, el libro y quién cobró ya cargados. */
    @EntityGraph(attributePaths = { "cobradoPor", "prestamo", "prestamo.usuario", "prestamo.ejemplar",
            "prestamo.ejemplar.libro" })
    List<Multa> findTop20ByEstadoOrderByCobradoEnDesc(Multa.Estado estado);
}
