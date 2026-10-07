package com.biblioteca.web.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.biblioteca.web.security.UsuarioActual;
import com.biblioteca.web.security.UsuarioPrincipal;
import com.biblioteca.web.service.TurnoService;

/** La página que ve una recepcionista cuando intenta entrar a la ventanilla fuera de su turno. */
@Controller
public class TurnoController {

    private final TurnoService turnos;
    private final UsuarioActual usuarioActual;
    private final boolean exigir;

    public TurnoController(TurnoService turnos, UsuarioActual usuarioActual,
                           @Value("${app.turnos.exigir:true}") boolean exigir) {
        this.turnos = turnos;
        this.usuarioActual = usuarioActual;
        this.exigir = exigir;
    }

    @GetMapping("/recepcion/fuera-de-turno")
    public String fueraDeTurno(Model model) {
        UsuarioPrincipal yo = usuarioActual.principal().orElse(null);
        if (yo == null) {
            return "redirect:/login";
        }
        TurnoService.Estado estado = turnos.estado(yo.getId());
        if (!exigir || estado.enTurno()) {
            return "redirect:/recepcion";                  // ya empezó su turno: puede entrar
        }
        boolean esLector = yo.getAuthorities().stream().anyMatch(a -> "ROLE_LECTOR".equals(a.getAuthority()));
        model.addAttribute("estado", estado);
        model.addAttribute("ahora", turnos.ahoraTexto());
        model.addAttribute("esLector", esLector);
        return "recepcion/fuera-de-turno";
    }
}
