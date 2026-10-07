package com.biblioteca.web.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.biblioteca.web.entity.HistorialLectura;

public interface HistorialLecturaRepository extends JpaRepository<HistorialLectura, Long> {

    // ---- Paso 4 (Lector) ----

    /** Todas las consultas del lector, la más reciente primero, con el libro y sus autores cargados. */
    @EntityGraph(attributePaths = { "libro", "libro.autores" })
    List<HistorialLectura> findConLibroByUsuarioIdOrderByFechaConsultaDesc(Long usuarioId);

    @Modifying
    @Query("delete from HistorialLectura h where h.usuario.id = :usuarioId")
    int borrarDeUsuario(@Param("usuarioId") Long usuarioId);

    // ---- Catálogo del Administrador ----

    long countByLibroId(Long libroId);
}
