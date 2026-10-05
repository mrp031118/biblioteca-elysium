package com.biblioteca.web.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashSet;
import java.util.Set;

/** Un título (físico o en línea). Cada copia física es un Ejemplar. */
@Entity
@Table(name = "libro")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Libro {

    public enum Formato { FISICO, EN_LINEA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = true, length = 17)
    private String isbn;

    @Column(nullable = false, length = 250)
    private String titulo;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "editorial_id", nullable = true)
    private Editorial editorial;

    @Column(nullable = false)
    private int paginas;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Formato formato;

    @Column(nullable = false, length = 300)
    private String portadaUrl;

    @Column(nullable = true, length = 300)
    private String archivoUrl;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "libro_autor",
            joinColumns = @JoinColumn(name = "libro_id"),
            inverseJoinColumns = @JoinColumn(name = "autor_id"))
    private Set<Autor> autores = new HashSet<>();

}
