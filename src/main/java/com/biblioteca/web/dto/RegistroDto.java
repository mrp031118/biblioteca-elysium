package com.biblioteca.web.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Datos del formulario de registro. Sigue las columnas de la tabla usuario:
 * nombres, apellidos, dni, correo y password (que el backend guardará como password_hash con BCrypt).
 * Las demás columnas (estado, veces_bloqueado, codigo_qr, fecha_registro) las pone el sistema.
 * Es una clase normal (con getters y setters) porque Thymeleaf la usa con th:field.
 */

public class RegistroDto {

    @NotBlank(message = "Ingresa tus nombres")
    @Size(max = 100, message = "Máximo 100 caracteres")
    private String nombres;
 
    @NotBlank(message = "Ingresa tus apellidos")
    @Size(max = 100, message = "Máximo 100 caracteres")
    private String apellidos;
 
    @NotBlank(message = "Ingresa tu DNI")
    @Pattern(regexp = "^[0-9]{8}$", message = "El DNI debe tener exactamente 8 dígitos")
    private String dni;
 
    @NotBlank(message = "Ingresa tu número de celular")
    @Pattern(regexp = "^9[0-9]{8}$", message = "Escribe un celular de 9 dígitos que empiece con 9")
    private String telefono;
 
    @NotBlank(message = "Ingresa tu correo electrónico")
    @Email(message = "Escribe un correo válido")
    @Size(max = 150, message = "Máximo 150 caracteres")
    private String correo;
 
    // BCrypt solo procesa hasta 72 caracteres, por eso ese máximo
    @NotBlank(message = "Crea una contraseña")
    @Size(min = 6, max = 72, message = "La contraseña debe tener entre 6 y 72 caracteres")
    private String contrasena;
 
    @AssertTrue(message = "Debes aceptar las normas de uso")
    private boolean aceptaNormas;
 
    public String getNombres() {
        return nombres;
    }
 
    public void setNombres(String nombres) {
        this.nombres = nombres;
    }
 
    public String getApellidos() {
        return apellidos;
    }
 
    public void setApellidos(String apellidos) {
        this.apellidos = apellidos;
    }
 
    public String getDni() {
        return dni;
    }
 
    public void setDni(String dni) {
        this.dni = dni;
    }
 
    public String getTelefono() {
        return telefono;
    }
 
    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }
 
    public String getCorreo() {
        return correo;
    }
 
    public void setCorreo(String correo) {
        this.correo = correo;
    }
 
    public String getContrasena() {
        return contrasena;
    }
 
    public void setContrasena(String contrasena) {
        this.contrasena = contrasena;
    }
 
    public boolean isAceptaNormas() {
        return aceptaNormas;
    }
 
    public void setAceptaNormas(boolean aceptaNormas) {
        this.aceptaNormas = aceptaNormas;
    }

}
