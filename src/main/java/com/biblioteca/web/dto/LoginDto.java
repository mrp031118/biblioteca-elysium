package com.biblioteca.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Datos del formulario de inicio de sesión.
 * Es una clase normal (con getters y setters) porque Thymeleaf la usa con th:field.
 */

public class LoginDto {

    @NotBlank(message = "Ingresa tu correo electrónico")
    @Email(message = "Escribe un correo válido")
    private String correo;
 
    @NotBlank(message = "Ingresa tu contraseña")
    private String contrasena;
 
    private boolean recordarme;
 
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
 
    public boolean isRecordarme() {
        return recordarme;
    }
 
    public void setRecordarme(boolean recordarme) {
        this.recordarme = recordarme;
    }

}
