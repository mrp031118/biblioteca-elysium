package com.biblioteca.web.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Envía correos con la API HTTP de Brevo (https://api.brevo.com/v3/smtp/email).
 *
 * ¿Por qué no SMTP (Gmail)? El plan gratuito de Render bloquea la salida por los puertos SMTP (25, 465 y 587):
 * el correo funcionaría en tu PC pero no en producción. Brevo recibe el correo por HTTPS (puerto 443), que no se bloquea.
 *
 * Configuración (variables de entorno o .env):
 *   BREVO_API_KEY            la API key de Brevo (SMTP & API → API Keys)
 *   CORREO_REMITENTE         el correo verificado como remitente en Brevo (Senders)
 *   CORREO_REMITENTE_NOMBRE  el nombre que verá el lector (por defecto "Biblioteca Elysium")
 *
 * Si falta la API key o el remitente, NO se envía nada: el sistema escribe el enlace en la consola
 * (útil para probar en tu PC sin configurar Brevo).
 */
@Service
public class CorreoService {

    private static final Logger log = LoggerFactory.getLogger(CorreoService.class);
    private static final URI BREVO = URI.create("https://api.brevo.com/v3/smtp/email");

    private final String apiKey;
    private final String remitente;
    private final String remitenteNombre;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public CorreoService(@Value("${app.correo.brevo-api-key:}") String apiKey,
                         @Value("${app.correo.remitente:}") String remitente,
                         @Value("${app.correo.remitente-nombre:Biblioteca Elysium}") String remitenteNombre) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.remitente = remitente == null ? "" : remitente.trim();
        this.remitenteNombre = remitenteNombre == null || remitenteNombre.isBlank() ? "Biblioteca Elysium" : remitenteNombre.trim();
    }

    /** ¿Están la API key y el remitente? */
    public boolean configurado() {
        return !apiKey.isEmpty() && !remitente.isEmpty();
    }

    /** Envía un correo HTML. Devuelve true si Brevo lo aceptó. Nunca lanza excepciones: los errores quedan en el log. */
    public boolean enviar(String para, String nombre, String asunto, String html) {
        if (!configurado()) {
            log.warn("Correo NO enviado a {} (falta BREVO_API_KEY o CORREO_REMITENTE). Asunto: {}", para, asunto);
            return false;
        }
        String cuerpo = "{"
                + "\"sender\":{\"name\":" + json(remitenteNombre) + ",\"email\":" + json(remitente) + "},"
                + "\"to\":[{\"email\":" + json(para) + ",\"name\":" + json(nombre == null || nombre.isBlank() ? para : nombre) + "}],"
                + "\"subject\":" + json(asunto) + ","
                + "\"htmlContent\":" + json(html)
                + "}";
        HttpRequest pedido = HttpRequest.newBuilder(BREVO)
                .timeout(Duration.ofSeconds(15))
                .header("api-key", apiKey)
                .header("accept", "application/json")
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
                .build();
        try {
            HttpResponse<String> r = http.send(pedido, HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 == 2) {
                log.info("Correo enviado a {} ({})", para, asunto);
                return true;
            }
            log.error("Brevo rechazó el correo a {}: HTTP {} {}", para, r.statusCode(), r.body());
        } catch (IOException e) {
            log.error("No se pudo conectar con Brevo para enviar el correo a {}: {}", para, e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Se interrumpió el envío del correo a {}", para);
        }
        return false;
    }

    /** Texto → literal JSON con comillas (escapa comillas, barras y caracteres de control). */
    static String json(String texto) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : (texto == null ? "" : texto).toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
