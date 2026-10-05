package com.biblioteca.web.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Ejemplar;

public interface EjemplarRepository extends JpaRepository<Ejemplar, Long> {

    Optional<Ejemplar> findByCodigoBarras(String codigoBarras);

    long countByLibroIdAndEstado(Long libroId, Ejemplar.Estado estado);
}
