package com.biblioteca.web.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Guarda en disco los archivos que sube la recepcionista y devuelve la dirección con la que se abrirán.
 * El nombre del archivo lo inventa el sistema (nunca se usa el que viene del navegador):
 * así dos archivos no se pisan y nadie puede escribir fuera de la carpeta.
 */
@Service
public class ArchivosService {

    private static final Set<String> IMAGENES = Set.of("jpg", "jpeg", "png", "webp", "gif");
    private static final Set<String> DOCUMENTOS = Set.of("pdf", "epub");

    private final Path carpeta;

    public ArchivosService(@Value("${app.archivos.carpeta:uploads}") String carpeta) {
        this.carpeta = Path.of(carpeta).toAbsolutePath().normalize();
    }

    public boolean esImagen(MultipartFile f) {
        return IMAGENES.contains(extension(f));
    }

    public boolean esDocumento(MultipartFile f) {
        return DOCUMENTOS.contains(extension(f));
    }

    /** Guarda la portada y devuelve su dirección, por ejemplo /img/portadas/3f2a....jpg */
    public String guardarPortada(MultipartFile f) {
        return "/img/portadas/" + guardar(f, "portadas");
    }

    /** Guarda el libro en línea y devuelve su dirección, por ejemplo /docs/9b1c....pdf */
    public String guardarDocumento(MultipartFile f) {
        return "/docs/" + guardar(f, "docs");
    }

    /** Borra un archivo recién guardado (se usa si después falla el registro del libro). */
    public void borrar(String url) {
        if (url == null) {
            return;
        }
        String subcarpeta = url.startsWith("/docs/") ? "docs" : "portadas";
        String nombre = url.substring(url.lastIndexOf('/') + 1);
        try {
            Files.deleteIfExists(carpeta.resolve(subcarpeta).resolve(nombre));
        } catch (IOException e) {
            // no pasa nada: solo quedaría un archivo suelto en la carpeta
        }
    }

    private String guardar(MultipartFile f, String subcarpeta) {
        String nombre = UUID.randomUUID().toString().replace("-", "") + "." + extension(f);
        try {
            Path destino = carpeta.resolve(subcarpeta);
            Files.createDirectories(destino);
            Files.copy(f.getInputStream(), destino.resolve(nombre), StandardCopyOption.REPLACE_EXISTING);
            return nombre;
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el archivo en " + carpeta, e);
        }
    }

    private static String extension(MultipartFile f) {
        String nombre = f == null || f.getOriginalFilename() == null ? "" : f.getOriginalFilename();
        int punto = nombre.lastIndexOf('.');
        return punto < 0 ? "" : nombre.substring(punto + 1).toLowerCase(Locale.ROOT);
    }
}