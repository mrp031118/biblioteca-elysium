package com.biblioteca.web.config;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Publica los archivos que sube la recepcionista (portadas y libros en línea).
 * Se guardan en una carpeta del disco (app.archivos.carpeta, por defecto "uploads" junto al pom.xml),
 * no dentro del proyecto: así no se pierden al recompilar.
 *
 *   /img/portadas/**  ->  uploads/portadas/   (público, igual que el resto de /img)
 *   /docs/**          ->  uploads/docs/       (exige sesión: lo protege SeguridadConfig)
 *
 * Si el archivo no está en "uploads", se busca en src/main/resources/static como siempre.
 */
@Configuration
public class ArchivosConfig implements WebMvcConfigurer {

    private final String carpeta;

    public ArchivosConfig(@Value("${app.archivos.carpeta:uploads}") String carpeta) {
        this.carpeta = carpeta;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String base = Path.of(carpeta).toAbsolutePath().normalize().toUri().toString();    // file:/C:/.../uploads/
        if (!base.endsWith("/")) {
            base += "/";
        }
        registry.addResourceHandler("/img/portadas/**")
                .addResourceLocations(base + "portadas/", "classpath:/static/img/portadas/");
        registry.addResourceHandler("/docs/**")
                .addResourceLocations(base + "docs/", "classpath:/static/docs/");
    }
}
