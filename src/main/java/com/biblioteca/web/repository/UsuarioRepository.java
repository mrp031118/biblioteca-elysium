package com.biblioteca.web.repository;

import java.util.Collection;

import java.time.LocalDateTime;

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

    // ---- Administrador: personal, cuentas y reportes ----

    /** Usuarios que tienen al menos uno de esos roles, sin repetir. */
    @Query("select distinct u from Usuario u join u.roles r where r.nombre in :nombres")
    List<Usuario> conAlgunRol(@Param("nombres") Collection<Rol.Nombre> nombres);

    /** Cuántos usuarios con ese rol se registraron desde ese momento ("lectores nuevos"). */
    @Query("select count(distinct u) from Usuario u join u.roles r where r.nombre = :rol and u.fechaRegistro >= :desde")
    long contarConRolDesde(@Param("rol") Rol.Nombre rol, @Param("desde") LocalDateTime desde);

    /** Cuántos usuarios con ese rol están en ese estado. */
    @Query("select count(distinct u) from Usuario u join u.roles r where r.nombre = :rol and u.estado = :estado")
    long contarConRolYEstado(@Param("rol") Rol.Nombre rol, @Param("estado") Usuario.Estado estado);
}
