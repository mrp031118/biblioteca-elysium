package com.biblioteca.web.controller;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Entrega los archivos que sube la recepcionista: las portadas y los libros en línea.
 *
 *   /img/portadas/{nombre}  ->  uploads/portadas/{nombre}   (público, como el resto de /img)
 *   /docs/{nombre}          ->  uploads/docs/{nombre}       (exige sesión: lo protege SeguridadConfig)
 *
 * Lee el archivo directamente del disco, así funciona aunque la ruta del proyecto tenga espacios o tildes
 * (por ejemplo "INTEGRADOR II"). Si no está en "uploads", lo busca en src/main/resources/static, como antes.
 */
@Controller
public class ArchivosController {

    /** Solo nombres simples (letras, números, punto, guion): nadie puede pedir archivos de otras carpetas. */
    private static final Pattern NOMBRE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,150}$");

    private final Path carpeta;

    public ArchivosController(@Value("${app.archivos.carpeta:uploads}") String carpeta) {
        this.carpeta = Path.of(carpeta).toAbsolutePath().normalize();
    }

    @GetMapping("/img/portadas/{nombre}")
    public ResponseEntity<Resource> portada(@PathVariable String nombre) {
        return entregar("portadas", "static/img/portadas/", nombre);
    }

    @GetMapping("/docs/{nombre}")
    public ResponseEntity<Resource> documento(@PathVariable String nombre) {
        return entregar("docs", "static/docs/", nombre);
    }

    private ResponseEntity<Resource> entregar(String subcarpeta, String enElProyecto, String nombre) {
        if (!NOMBRE.matcher(nombre).matches() || nombre.contains("..")) {
            return ResponseEntity.notFound().build();
        }
        Path enDisco = carpeta.resolve(subcarpeta).resolve(nombre);
        Resource archivo = Files.isRegularFile(enDisco) ? new FileSystemResource(enDisco)
                                                        : new ClassPathResource(enElProyecto + nombre);
        if (!archivo.exists() || !archivo.isReadable()) {
            return ResponseEntity.notFound().build();
        }
        MediaType tipo = MediaTypeFactory.getMediaType(nombre).orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok()
                .contentType(tipo)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())   // el nombre es único: no cambia
                .body(archivo);
    }
}