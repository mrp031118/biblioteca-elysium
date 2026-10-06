package com.biblioteca.web.repository;


import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Autor;

public interface AutorRepository extends JpaRepository<Autor, Long> {

    // ---- Inventario (Recepcionista) ----

    Optional<Autor> findFirstByNombreIgnoreCase(String nombre);

    /** El registro "Autor Anónimo" (es_anonimo = true) que crea el script inicial. */
    Optional<Autor> findFirstByEsAnonimoTrue();
}
