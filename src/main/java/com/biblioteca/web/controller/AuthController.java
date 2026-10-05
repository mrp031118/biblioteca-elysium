package com.biblioteca.web.controller;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import com.biblioteca.web.dto.LoginDto;
import com.biblioteca.web.dto.RegistroDto;
import com.biblioteca.web.security.RutasPorRol;
import com.biblioteca.web.service.RegistroService;

import jakarta.validation.Valid;

@Controller
public class AuthController {

    private final RegistroService registroService;

    public AuthController(RegistroService registroService) {
        this.registroService = registroService;
    }

    // ---------- Login ----------
    // El POST /login ya NO está aquí: lo procesa Spring Security (ver SeguridadConfig).

    @GetMapping("/login")
    public String login(Authentication autenticacion, Model model) {
        if (haySesion(autenticacion)) {
            return "redirect:/mi-espacio";      // si ya inició sesión, no necesita ver el login
        }
        model.addAttribute("loginDto", new LoginDto());
        return "auth/login";
    }

    /** Lleva a cada persona a su espacio según su rol. */
    @GetMapping("/mi-espacio")
    public String miEspacio(Authentication autenticacion) {
        return "redirect:" + RutasPorRol.inicio(autenticacion);
    }

    // ---------- Registro ----------

    @GetMapping("/registro")
    public String registro(Authentication autenticacion, Model model) {
        if (haySesion(autenticacion)) {
            return "redirect:/mi-espacio";
        }
        model.addAttribute("registroDto", new RegistroDto());
        return "auth/registro";
    }

    @PostMapping("/registro")
    public String procesarRegistro(@Valid @ModelAttribute("registroDto") RegistroDto registroDto,
                                   BindingResult resultado) {
        // El DNI y el correo son UNIQUE en la tabla usuario
        if (!resultado.hasFieldErrors("dni") && registroService.dniExiste(registroDto.getDni())) {
            resultado.rejectValue("dni", "duplicado", "Ya existe una cuenta con este DNI");
        }
        if (!resultado.hasFieldErrors("correo") && registroService.correoExiste(registroDto.getCorreo())) {
            resultado.rejectValue("correo", "duplicado", "Ya existe una cuenta con este correo");
        }
        if (resultado.hasErrors()) {
            return "auth/registro";
        }

        try {
            registroService.registrarLector(registroDto);
        } catch (DataIntegrityViolationException e) {
            // Dos personas se registraron al mismo tiempo con el mismo dato
            resultado.rejectValue("correo", "duplicado", "No pudimos crear la cuenta: el DNI o el correo ya están registrados");
            return "auth/registro";
        }
        return "redirect:/login?registrado";
    }

    private static boolean haySesion(Authentication a) {
        return a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken);
    }
}
