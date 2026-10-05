package com.biblioteca.web.security;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Seguridad de la aplicación (Spring Security 7):
 *  - páginas públicas: inicio, catálogo, nosotros, login y registro;
 *  - /lector solo para LECTOR, /recepcion para RECEPCIONISTA, /admin para ADMIN;
 *  - todo lo demás exige sesión (incluidos los PDF de la biblioteca digital).
 * El POST /login lo procesa Spring Security; las contraseñas se comparan con BCrypt.
 */
@Configuration
@EnableWebSecurity
public class SeguridadConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain filtros(HttpSecurity http,
                                @Value("${app.recordarme.clave}") String claveRecordarme) throws Exception {
        http
            .authorizeHttpRequests(a -> a
                .requestMatchers("/css/**", "/js/**", "/img/**", "/webjars/**", "/favicon.ico", "/error").permitAll()
                .requestMatchers("/", "/catalogo/**", "/nosotros", "/login", "/registro", "/recuperar").permitAll()
                .requestMatchers("/lector/**").hasRole("LECTOR")
                .requestMatchers("/recepcion/**").hasRole("RECEPCIONISTA")
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .formLogin(f -> f
                .loginPage("/login")
                .loginProcessingUrl("/login")
                .usernameParameter("correo")            // nombres de los campos de tu login.html
                .passwordParameter("contrasena")
                .successHandler(this::alInicioDelRol)
                .failureHandler(this::fallo))
            .rememberMe(r -> r
                .key(claveRecordarme)
                .rememberMeParameter("recordarme")      // la casilla "Recordarme"
                .tokenValiditySeconds(14 * 24 * 60 * 60))
            .logout(l -> l
                .logoutUrl("/logout")                   // se usa con POST (lleva token CSRF)
                .logoutSuccessUrl("/login?salio")
                .deleteCookies("JSESSIONID"))
            // El lector en línea muestra el PDF en un iframe de la misma página
            .headers(h -> h.frameOptions(fo -> fo.sameOrigin()));
        return http.build();
    }

    /** Cada rol entra a su espacio. */
    private void alInicioDelRol(HttpServletRequest req, HttpServletResponse res, Authentication auth)
            throws IOException {
        res.sendRedirect(req.getContextPath() + RutasPorRol.inicio(auth));
    }

    /** Cuenta INACTIVA o credenciales incorrectas (mensajes distintos en el login). */
    private void fallo(HttpServletRequest req, HttpServletResponse res, AuthenticationException ex)
            throws IOException {
        String destino = ex instanceof DisabledException ? "/login?inactivo" : "/login?error";
        res.sendRedirect(req.getContextPath() + destino);
    }
}
