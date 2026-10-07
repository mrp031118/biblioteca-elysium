package com.biblioteca.web.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import java.time.LocalDate;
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

    // ---- Paso 5 (Recepcionista) ----

    /** Préstamos abiertos de un título (para devolver escribiendo el ISBN en vez del código de barras). */
    List<Prestamo> findByEjemplarLibroIdAndEstadoIn(Long libroId, Collection<Prestamo.Estado> estados);

    // Números del panel
    long countByFechaPrestamo(LocalDate fecha);

    long countByEstadoAndFechaDevolucion(Prestamo.Estado estado, LocalDate fecha);

    long countByEstadoInAndFechaLimite(Collection<Prestamo.Estado> estados, LocalDate fecha);

    long countByEstadoInAndFechaLimiteBefore(Collection<Prestamo.Estado> estados, LocalDate fecha);

    long countByEstadoInAndFechaLimiteBetween(Collection<Prestamo.Estado> estados, LocalDate desde, LocalDate hasta);

    // Actividad de ventanilla: los últimos préstamos y las últimas devoluciones
    @EntityGraph(attributePaths = { "usuario", "entregadoPor", "ejemplar", "ejemplar.libro" })
    List<Prestamo> findTop5ByOrderByCreadoEnDesc();

    @EntityGraph(attributePaths = { "usuario", "recibidoPor", "ejemplar", "ejemplar.libro" })
    List<Prestamo> findTop5ByEstadoOrderByDevueltoEnDesc(Prestamo.Estado estado);

    // ---- Paso 6 (tareas programadas) ----

    /**
     * Pasa a VENCIDO los préstamos ACTIVO cuya fecha límite ya pasó. Es un solo UPDATE en la base:
     * así no pisa un préstamo que la ventanilla esté devolviendo en ese mismo instante.
     */
    @Modifying
    @Query(value = "UPDATE prestamo SET estado = 'VENCIDO' WHERE estado = 'ACTIVO' AND fecha_limite < :hoy",
            nativeQuery = true)
    int marcarVencidos(@Param("hoy") LocalDate hoy);

    /** Préstamos abiertos cuya fecha límite fue ese día o antes (para el bloqueo a los 3 días). */
    List<Prestamo> findByEstadoInAndFechaLimiteLessThanEqual(Collection<Prestamo.Estado> estados, LocalDate fecha);

    // ---- Consulta de lectores (Recepcionista) ----

    /** Todos los préstamos en esos estados, con el lector, la copia, el libro y sus autores cargados. */
    @EntityGraph(attributePaths = { "usuario", "ejemplar", "ejemplar.libro", "ejemplar.libro.autores" })
    List<Prestamo> findConTodoByEstadoIn(Collection<Prestamo.Estado> estados);

    // ---- Consulta de préstamos (Recepcionista) ----

    long countByEstadoIn(Collection<Prestamo.Estado> estados);

    /** Préstamos en esos estados con el lector, la copia, el libro y quién lo entregó ya cargados. */
    @EntityGraph(attributePaths = { "usuario", "ejemplar", "ejemplar.libro", "entregadoPor" })
    List<Prestamo> findParaListaByEstadoIn(Collection<Prestamo.Estado> estados);

    /** Los 100 préstamos devueltos más recientes, con el lector, la copia, el libro y quién lo recibió. */
    @EntityGraph(attributePaths = { "usuario", "ejemplar", "ejemplar.libro", "recibidoPor" })
    List<Prestamo> findTop100ByEstadoOrderByDevueltoEnDesc(Prestamo.Estado estado);

    // ---- Catálogo del Administrador ----

    /** ¿Cuántas veces se prestó esa copia? (una copia con historial no se puede eliminar) */
    long countByEjemplarId(Long ejemplarId);
}
