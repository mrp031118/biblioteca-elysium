package com.biblioteca.web.repository;

import com.biblioteca.web.entity.Rol;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByCorreo(String correo);

    Optional<Usuario> findByDni(String dni);

    Optional<Usuario> findByCodigoQr(String codigoQr);

    boolean existsByCorreo(String correo);

    boolean existsByDni(String dni);

    // ---- Paso 5 (Recepcionista) ----

    /**
     * Toma la fila del lector hasta que termine la transacción (SELECT ... FOR UPDATE).
     * Así dos ventanillas no pueden prestarle un libro al mismo lector a la vez y pasarse del máximo de 3.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> bloquearPorId(@Param("id") Long id);

    // ---- Paso 6 ----

    long countByEstado(Usuario.Estado estado);

    // ---- Consulta de lectores (Recepcionista) ----

    /** Los usuarios que tienen ese rol (usuario_rol). */
    List<Usuario> findByRolesNombre(Rol.Nombre nombre);
}
