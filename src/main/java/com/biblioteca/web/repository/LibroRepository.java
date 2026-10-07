package com.biblioteca.web.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.biblioteca.web.entity.Libro;

import jakarta.persistence.LockModeType;

public interface LibroRepository extends JpaRepository<Libro, Long> {

    Optional<Libro> findByIsbn(String isbn);

    // ---- Paso 4 (catálogo) ----

    /** Libros de un formato con sus autores y su editorial ya cargados. */
    @EntityGraph(attributePaths = { "autores", "editorial" })
    List<Libro> findConAutoresByFormato(Libro.Formato formato);

    @EntityGraph(attributePaths = { "autores", "editorial" })
    List<Libro> findConAutoresByIdIn(Collection<Long> ids);

    @EntityGraph(attributePaths = { "autores", "editorial" })
    Optional<Libro> findConAutoresById(Long id);

    /**
     * Lee el libro y lo deja "tomado" hasta que termine la transacción (SELECT ... FOR UPDATE).
     * Así dos lectores que reservan el mismo título a la vez no reciben el mismo puesto en la fila.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Libro l where l.id = :id")
    Optional<Libro> bloquearPorId(@Param("id") Long id);

    // ---- Paso 4 (favoritos): tabla favorito (usuario_id, libro_id, fecha) ----

    /** Ids de los libros favoritos del lector, el más reciente primero. */
    @Query(value = "SELECT libro_id FROM favorito WHERE usuario_id = :usuarioId ORDER BY fecha DESC, libro_id",
            nativeQuery = true)
    List<Long> idsFavoritos(@Param("usuarioId") Long usuarioId);

    /** Agrega el favorito; si ya existía no hace nada. La columna fecha la pone la base (DEFAULT NOW()). */
    @Modifying
    @Query(value = "INSERT INTO favorito (usuario_id, libro_id) VALUES (:usuarioId, :libroId) ON CONFLICT DO NOTHING",
            nativeQuery = true)
    int agregarFavorito(@Param("usuarioId") Long usuarioId, @Param("libroId") Long libroId);

    /** Devuelve 1 si lo quitó, 0 si no era favorito. */
    @Modifying
    @Query(value = "DELETE FROM favorito WHERE usuario_id = :usuarioId AND libro_id = :libroId", nativeQuery = true)
    int quitarFavorito(@Param("usuarioId") Long usuarioId, @Param("libroId") Long libroId);

    // ---- Paso 5 (Recepcionista) ----

    /** Busca por ISBN sin importar los guiones: la pistola lectora envía solo los 13 dígitos. */
    @Query(value = "SELECT * FROM libro WHERE REPLACE(isbn, '-', '') = :isbn", nativeQuery = true)
    Optional<Libro> buscarPorIsbnSinGuiones(@Param("isbn") String isbn);

    // ---- Inventario (Recepcionista) ----

    /** Todos los libros (físicos y en línea), el más nuevo primero, con autores y editorial cargados. */
    @EntityGraph(attributePaths = { "autores", "editorial" })
    List<Libro> findConAutoresByOrderByIdDesc();

    // ---- Catálogo del Administrador ----

    long countByEditorialId(Long editorialId);

    /** Libros en los que figura ese autor (tabla libro_autor). */
    long countByAutoresId(Long autorId);

    /** Al eliminar un libro se quitan sus "favoritos": son solo marcadores de los lectores. */
    @Modifying
    @Query(value = "DELETE FROM favorito WHERE libro_id = :libroId", nativeQuery = true)
    int quitarDeFavoritos(@Param("libroId") Long libroId);
}
