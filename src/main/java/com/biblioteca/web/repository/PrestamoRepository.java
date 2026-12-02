package com.biblioteca.web.repository;

import java.time.LocalDateTime;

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

    // ---- Dashboard y reportes del Administrador ----

    /** Fechas de los préstamos desde ese día (para contar por mes). */
    @Query("select p.fechaPrestamo from Prestamo p where p.fechaPrestamo >= :desde")
    List<LocalDate> fechasPrestamoDesde(@Param("desde") LocalDate desde);

    /** Fechas de las devoluciones desde ese día (los préstamos sin devolver no tienen fecha y no entran). */
    @Query("select p.fechaDevolucion from Prestamo p where p.fechaDevolucion >= :desde")
    List<LocalDate> fechasDevolucionDesde(@Param("desde") LocalDate desde);

    /** Devoluciones desde ese día que llegaron a tiempo (en la fecha límite o antes). */
    @Query("select count(p) from Prestamo p where p.fechaDevolucion >= :desde and p.fechaDevolucion <= p.fechaLimite")
    long contarDevolucionesATiempoDesde(@Param("desde") LocalDate desde);

    /** Préstamos por libro desde ese día, el más pedido primero. Cada fila: [libro_id, cantidad]. */
    @Query("select p.ejemplar.libro.id, count(p) from Prestamo p where p.fechaPrestamo >= :desde "
            + "group by p.ejemplar.libro.id order by count(p) desc")
    List<Object[]> contarPorLibroDesde(@Param("desde") LocalDate desde);

    /** Préstamos por sección de la estantería desde ese día. Cada fila: [seccion, cantidad]. */
    @Query("select p.ejemplar.ubicacion.seccion, count(p) from Prestamo p where p.fechaPrestamo >= :desde "
            + "group by p.ejemplar.ubicacion.seccion order by count(p) desc")
    List<Object[]> contarPorSeccionDesde(@Param("desde") LocalDate desde);

    /** Préstamos entregados por cada recepcionista desde ese día. Cada fila: [usuario_id, cantidad]. */
    @Query("select p.entregadoPor.id, count(p) from Prestamo p where p.fechaPrestamo >= :desde group by p.entregadoPor.id")
    List<Object[]> contarEntregasPorPersonaDesde(@Param("desde") LocalDate desde);

    /** Devoluciones recibidas por cada recepcionista desde ese día. Cada fila: [usuario_id, cantidad]. */
    @Query("select p.recibidoPor.id, count(p) from Prestamo p where p.recibidoPor is not null "
            + "and p.fechaDevolucion >= :desde group by p.recibidoPor.id")
    List<Object[]> contarRecepcionesPorPersonaDesde(@Param("desde") LocalDate desde);

    /** Momento exacto de cada préstamo desde ese día (para saber en qué turno se hizo). */
    @Query("select p.creadoEn from Prestamo p where p.fechaPrestamo >= :desde")
    List<LocalDateTime> momentosPrestamoDesde(@Param("desde") LocalDate desde);

    /** Momento exacto de cada devolución desde ese día. */
    @Query("select p.devueltoEn from Prestamo p where p.devueltoEn is not null and p.fechaDevolucion >= :desde")
    List<LocalDateTime> momentosDevolucionDesde(@Param("desde") LocalDate desde);
}
