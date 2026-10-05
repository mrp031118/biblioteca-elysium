package com.biblioteca.web.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Prestamo;

public interface PrestamoRepository extends JpaRepository<Prestamo, Long> {

    List<Prestamo> findByUsuarioIdAndEstadoIn(Long usuarioId, Collection<Prestamo.Estado> estados);

    long countByUsuarioIdAndEstadoIn(Long usuarioId, Collection<Prestamo.Estado> estados);

    Optional<Prestamo> findByEjemplarIdAndEstadoIn(Long ejemplarId, Collection<Prestamo.Estado> estados);
}
