package com.biblioteca.web.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Cualquier persona que entra al sistema: lector, recepcionista o administrador. */
@Entity
@Table(name = "usuario")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Usuario {

    public enum Estado { ACTIVO, BLOQUEADO, BLOQUEADO_PERMANENTE, INACTIVO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombres;

    @Column(nullable = false, length = 100)
    private String apellidos;

    @Column(nullable = false, length = 8)
    @JdbcTypeCode(SqlTypes.CHAR)   // la columna es CHAR(n), no VARCHAR
    private String dni;

    @Column(nullable = false, length = 150)
    private String correo;

    @Column(nullable = false, length = 9)
    @JdbcTypeCode(SqlTypes.CHAR)   // la columna es CHAR(n), no VARCHAR
    private String telefono;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private Estado estado = Estado.ACTIVO;

    @Column(nullable = false)
    private int vecesBloqueado = 0;

    @Column(nullable = true, length = 100)
    private String codigoQr;

    @Column(nullable = false)
    private LocalDateTime fechaRegistro;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "usuario_rol",
            joinColumns = @JoinColumn(name = "usuario_id"),
            inverseJoinColumns = @JoinColumn(name = "rol_id"))
    private Set<Rol> roles = new HashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "favorito",
            joinColumns = @JoinColumn(name = "usuario_id"),
            inverseJoinColumns = @JoinColumn(name = "libro_id"))
    private Set<Libro> favoritos = new HashSet<>();

    /** Estas columnas tienen DEFAULT en la base de datos; aquí se completan al guardar. */
    @PrePersist
    void antesDeGuardar() {
        if (fechaRegistro == null) {
            fechaRegistro = LocalDateTime.now();
        }
    }

}
