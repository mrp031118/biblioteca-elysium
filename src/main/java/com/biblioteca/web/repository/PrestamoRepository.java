package com.biblioteca.web.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Prestamo;

public interface PrestamoRepository extends JpaRepository<Prestamo, Long> {

    List<Prestamo> findByUsuarioIdAndEstadoIn(Long usuarioId, Collection<Prestamo.Estado> estados);

    long countByUsuarioIdAndEstadoIn(Long usuarioId, Collection<Prestamo.Estado> estados);

    Optional<Prestamo> findByEjemplarIdAndEstadoIn(Long ejemplarId, Collection<Prestamo.Estado> estados);

    // ---- Paso 4 (Lector) ----

    /** Préstamos del lector con su ejemplar, libro y autores ya cargados (una sola consulta). */
    @EntityGraph(attributePaths = { "ejemplar", "ejemplar.libro", "ejemplar.libro.autores" })
    List<Prestamo> findConLibroByUsuarioIdAndEstadoIn(Long usuarioId, Collection<Prestamo.Estado> estados);

    long countByUsuarioIdAndEstado(Long usuarioId, Prestamo.Estado estado);

    /** ¿El lector ya tiene prestada alguna copia de ese título? (regla "sin duplicidad") */
    boolean existsByUsuarioIdAndEjemplarLibroIdAndEstadoIn(Long usuarioId, Long libroId,
                                                           Collection<Prestamo.Estado> estados);
}
