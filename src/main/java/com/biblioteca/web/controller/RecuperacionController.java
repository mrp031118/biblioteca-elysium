package com.biblioteca.web.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.biblioteca.web.dto.AdminCatalogoDto.Resultado;
import com.biblioteca.web.service.RecuperacionService;

/**
 * "¿Olvidaste tu contraseña?"
 *   GET  /recuperar            formulario para escribir el correo
 *   POST /recuperar            crea el enlace y lo envía (la respuesta es la misma exista o no el correo)
 *   GET  /restablecer?token=   formulario de nueva contraseña (si el enlace sigue vigente)
 *   POST /restablecer          guarda la nueva contraseña
 * Son páginas públicas (SeguridadConfig).
 */
@Controller
public class RecuperacionController {

    private final RecuperacionService recuperacion;
    private final String urlPublica;

    public RecuperacionController(RecuperacionService recuperacion, @Value("${app.url-publica:}") String urlPublica) {
        this.recuperacion = recuperacion;
        this.urlPublica = urlPublica == null ? "" : urlPublica.trim();
    }

    @GetMapping("/recuperar")
    public String recuperar() {
        return "auth/recuperar";
    }

    @PostMapping("/recuperar")
    public String pedirEnlace(@RequestParam(required = false) String correo) {
        recuperacion.crearEnlace(correo).ifPresent(e -> recuperacion.enviar(e, baseUrl()));
        return "redirect:/recuperar?enviado";            // misma respuesta siempre: no revela si el correo existe
    }

    @GetMapping("/restablecer")
    public String restablecer(@RequestParam(required = false) String token, Model model) {
        model.addAttribute("token", token);
        model.addAttribute("valido", recuperacion.valido(token));
        return "auth/restablecer";
    }

    @PostMapping("/restablecer")
    public String guardarNueva(@RequestParam(required = false) String token,
                               @RequestParam(required = false) String contrasena,
                               @RequestParam(required = false) String confirmacion, Model model) {
        Resultado r = recuperacion.restablecer(token, contrasena, confirmacion);
        if (r.ok()) {
            return "redirect:/login?restablecida";
        }
        model.addAttribute("token", token);
        model.addAttribute("valido", recuperacion.valido(token));
        model.addAttribute("error", r.mensaje());
        return "auth/restablecer";
    }

    /**
     * La dirección del sitio para armar el enlace del correo. Si APP_URL_PUBLICA está definida se usa esa;
     * si no, la de la petición actual (en Render llega como https gracias a server.forward-headers-strategy).
     */
    private String baseUrl() {
        if (!urlPublica.isEmpty()) {
            return urlPublica.endsWith("/") ? urlPublica.substring(0, urlPublica.length() - 1) : urlPublica;
        }
        return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
    }
}
