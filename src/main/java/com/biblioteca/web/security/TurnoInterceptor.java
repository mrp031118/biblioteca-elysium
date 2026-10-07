package com.biblioteca.web.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.biblioteca.web.service.TurnoService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Cierra la ventanilla fuera de horario: antes de CADA página o acción de /recepcion comprueba
 * que la recepcionista esté dentro de su turno. Si no lo está, no se ejecuta nada y se le muestra el aviso.
 *
 * Se revisa en cada petición (no solo al iniciar sesión) para que, si el turno termina mientras está
 * trabajando, la siguiente acción ya no pase.
 *
 *  - El Administrador nunca queda bloqueado.
 *  - app.turnos.exigir=false (application.properties) apaga el control: útil para desarrollar de noche.
 */
@Component
public class TurnoInterceptor implements HandlerInterceptor {

    public static final String PAGINA_AVISO = "/recepcion/fuera-de-turno";

    private final TurnoService turnos;
    private final UsuarioActual usuarioActual;
    private final boolean exigir;

    public TurnoInterceptor(TurnoService turnos, UsuarioActual usuarioActual,
                            @Value("${app.turnos.exigir:true}") boolean exigir) {
        this.turnos = turnos;
        this.usuarioActual = usuarioActual;
        this.exigir = exigir;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if (!exigir || usuarioActual.principal().isEmpty() || esAdmin()) {
            return true;
        }
        if (turnos.estado(usuarioActual.id()).enTurno()) {
            return true;
        }
        res.sendRedirect(req.getContextPath() + PAGINA_AVISO);     // la página o la acción pedida NO se ejecuta
        return false;
    }

    private static boolean esAdmin() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.getAuthorities().stream().anyMatch(g -> "ROLE_ADMIN".equals(g.getAuthority()));
    }
}
