package com.biblioteca.web.repository;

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
}
