package com.biblioteca.web.repository;


import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Editorial;

public interface EditorialRepository extends JpaRepository<Editorial, Long> {

    // ---- Inventario (Recepcionista) ----

    Optional<Editorial> findFirstByNombreIgnoreCase(String nombre);

    List<Editorial> findAllByOrderByNombreAsc();
}
