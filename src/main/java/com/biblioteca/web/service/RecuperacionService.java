package com.biblioteca.web.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import com.biblioteca.web.dto.AdminCatalogoDto.Resultado;
import com.biblioteca.web.entity.TokenRecuperacion;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.TokenRecuperacionRepository;
import com.biblioteca.web.repository.UsuarioRepository;

/**
 * Recuperación de contraseña por correo (tabla token_recuperacion).
 *
 *  1. El usuario escribe su correo en /recuperar. SIEMPRE se le responde lo mismo ("si el correo está registrado, te
 *     llegará un enlace") para no revelar qué correos tienen cuenta.
 *  2. Si existe y no está INACTIVO: se anulan sus enlaces anteriores y se crea uno nuevo que vence en 30 minutos.
 *     En la base NO se guarda el enlace tal cual sino su huella SHA-256: si alguien leyera la tabla, no podría usarlo.
 *  3. El enlace /restablecer?token=... sirve UNA sola vez: al cambiar la contraseña queda usado = true.
 *
 * Para no inundar el correo de nadie, si ya se envió un enlace hace menos de 1 minuto no se envía otro.
 */
@Service
public class RecuperacionService {

    private static final Logger log = LoggerFactory.getLogger(RecuperacionService.class);
    public static final int MINUTOS_VIGENCIA = 30;
    private static final SecureRandom AZAR = new SecureRandom();

    /** Lo necesario para enviar el correo después de guardar el enlace (el envío va fuera de la transacción). */
    public record Enlace(String correo, String nombre, String token) {
    }

    private final UsuarioRepository usuarios;
    private final TokenRecuperacionRepository tokens;
    private final PasswordEncoder encoder;
    private final CorreoService correo;

    public RecuperacionService(UsuarioRepository usuarios, TokenRecuperacionRepository tokens,
                               PasswordEncoder encoder, CorreoService correo) {
        this.usuarios = usuarios;
        this.tokens = tokens;
        this.encoder = encoder;
        this.correo = correo;
    }

    /** Paso 2: crea el enlace (si corresponde). Vacío si el correo no existe, la cuenta está inactiva o se pidió hace poco. */
    @Transactional
    public Optional<Enlace> crearEnlace(String correoIngresado) {
        String clave = correoIngresado == null ? "" : correoIngresado.trim().toLowerCase(Locale.ROOT);
        Usuario u = usuarios.findByCorreo(clave).orElse(null);
        if (u == null || u.getEstado() == Usuario.Estado.INACTIVO) {
            return Optional.empty();
        }
        LocalDateTime ahora = LocalDateTime.now();
        for (TokenRecuperacion anterior : tokens.findByUsuarioIdAndUsadoFalse(u.getId())) {
            // Vence a los 30 min: si le quedan más de 29, se creó hace menos de 1 minuto
            if (anterior.getExpiraEn().isAfter(ahora.plusMinutes(MINUTOS_VIGENCIA - 1))) {
                return Optional.empty();
            }
            anterior.setUsado(true);                                   // el enlace anterior ya no sirve
        }

        byte[] bytes = new byte[32];
        AZAR.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);   // 43 caracteres, seguro para URL

        TokenRecuperacion t = new TokenRecuperacion();
        t.setUsuario(u);
        t.setToken(huella(token));
        t.setExpiraEn(ahora.plusMinutes(MINUTOS_VIGENCIA));
        t.setUsado(false);
        tokens.save(t);
        return Optional.of(new Enlace(u.getCorreo(), u.getNombres(), token));
    }

    /** Envía el correo con el enlace. baseUrl: "https://tu-app.onrender.com" o "http://localhost:8080". */
    public void enviar(Enlace e, String baseUrl) {
        String link = baseUrl + "/restablecer?token=" + e.token();
        if (!correo.configurado()) {
            // Modo desarrollo: sin Brevo, el enlace se muestra en la consola para poder probar
            log.warn("\n>>> RECUPERACIÓN (correo no configurado). Enlace para {}:\n>>> {}\n", e.correo(), link);
            return;
        }
        String nombre = HtmlUtils.htmlEscape(e.nombre());
        String html = """
                <div style="font-family:Arial,Helvetica,sans-serif;max-width:520px;margin:auto;color:#1d2a33">
                  <h2 style="color:#17405f;margin-bottom:4px">Biblioteca Elysium</h2>
                  <p>Hola, %s:</p>
                  <p>Recibimos un pedido para restablecer la contraseña de tu cuenta. Haz clic en el botón para crear una nueva:</p>
                  <p style="text-align:center;margin:28px 0">
                    <a href="%s" style="background:#17405f;color:#fff;padding:12px 22px;border-radius:6px;text-decoration:none;font-weight:bold">
                      Crear nueva contraseña</a>
                  </p>
                  <p style="font-size:13px;color:#5b6770">El enlace vence en %d minutos y solo se puede usar una vez.
                     Si tú no lo pediste, ignora este correo: tu contraseña no cambiará.</p>
                  <p style="font-size:12px;color:#8a949c;word-break:break-all">Si el botón no funciona, copia este enlace: %s</p>
                </div>
                """.formatted(nombre, link, MINUTOS_VIGENCIA, link);
        correo.enviar(e.correo(), e.nombre(), "Restablece tu contraseña · Biblioteca Elysium", html);
    }

    /** ¿El enlace existe, no se usó y no venció? */
    @Transactional(readOnly = true)
    public boolean valido(String token) {
        return buscarValido(token).isPresent();
    }

    /** Paso 3: guarda la nueva contraseña (BCrypt) y deja el enlace usado. */
    @Transactional
    public Resultado restablecer(String token, String contrasena, String confirmacion) {
        TokenRecuperacion t = buscarValido(token).orElse(null);
        if (t == null) {
            return new Resultado(false, "El enlace no es válido o ya venció. Pide uno nuevo.");
        }
        String nueva = contrasena == null ? "" : contrasena;
        if (nueva.length() < 6 || nueva.length() > 72) {
            return new Resultado(false, "La contraseña debe tener entre 6 y 72 caracteres.");
        }
        if (!nueva.equals(confirmacion)) {
            return new Resultado(false, "Las contraseñas no coinciden.");
        }
        Usuario u = t.getUsuario();
        u.setPasswordHash(encoder.encode(nueva));
        for (TokenRecuperacion otro : tokens.findByUsuarioIdAndUsadoFalse(u.getId())) {
            otro.setUsado(true);                                       // este y cualquier otro pendiente
        }
        log.info("Contraseña restablecida por correo para el usuario {}", u.getId());
        return new Resultado(true, "Tu contraseña se cambió. Ya puedes iniciar sesión.");
    }

    private Optional<TokenRecuperacion> buscarValido(String token) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }
        return tokens.findByToken(huella(token.trim()))
                .filter(t -> !t.isUsado())
                .filter(t -> t.getExpiraEn().isAfter(LocalDateTime.now()))
                .filter(t -> t.getUsuario().getEstado() != Usuario.Estado.INACTIVO);
    }

    /** SHA-256 en hexadecimal (64 caracteres): lo que se guarda en token_recuperacion.token. */
    static String huella(String token) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
