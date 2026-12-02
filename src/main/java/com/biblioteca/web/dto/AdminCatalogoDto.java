package com.biblioteca.web.dto;

import java.util.List;

/** Objetos de la Gestión de Catálogo del Administrador (espejo de las tablas libro, autor, editorial y ubicacion). */
public final class AdminCatalogoDto {

    private AdminCatalogoDto() {
    }

    public record Editorial(Long id, String nombre, int libros) {
    }

    /** anonimo = el registro especial «Autor Anónimo» (es_anonimo = TRUE): lo administra el sistema. */
    public record Autor(Long id, String nombre, boolean anonimo, int libros) {
    }

    public record Ubicacion(Long id, String estanteria, String seccion, int ejemplares) {
    }

    /** formato: FISICO | EN_LINEA. disponibles se CALCULA contando ejemplares en estado DISPONIBLE. */
    public record Libro(Long id, String isbn, String titulo, Long editorialId, String editorial, String autores,
                        List<Long> autorIds, int paginas, boolean fisico, String formato, String portadaUrl,
                        String archivoUrl, int disponibles, int total, int tono, String categoria, Integer anio,
                        int prestados) {

        public boolean agotado() {
            return fisico && total > 0 && disponibles == 0;
        }

        public boolean sinEjemplares() {
            return fisico && total == 0;
        }

        /** Con alguna copia prestada ahora mismo, el libro no se edita (se vería distinto de lo que tiene el lector). */
        public boolean enPrestamo() {
            return prestados > 0;
        }

        public String autorIdsCsv() {
            return String.join(",", autorIds.stream().map(String::valueOf).toList());
        }
    }

    /**
     * Una copia física, para la pantalla Ejemplares del Administrador.
     * estado: DISPONIBLE | PRESTADO | DANADO. veces = cuántas veces se prestó (con historial no se elimina).
     */
    public record Ejemplar(Long id, String codigo, Long libroId, String libro, String autores, Long ubicacionId,
                           String ubicacion, String estado, String registradoPor, String ingresoTexto, int veces) {
        public boolean prestado() {
            return "PRESTADO".equals(estado);
        }
    }

    public record ResumenEjemplares(int total, int disponibles, int prestados, int danados) {
    }

    public record ResumenCatalogo(int titulos, int ejemplaresDisponibles, int titulosSinStock) {
    }

    public record Stock(int total, int disponibles, int prestados, int danados) {
    }

    public record Resultado(boolean ok, String mensaje) {
    }

    /** Formulario de libro (crear o editar: id == null → crear). */
    public static class LibroForm {
        private Long id;
        private String formato = "FISICO";
        private String titulo;
        private String isbn;
        private Long editorialId;
        private List<Long> autores;
        private Integer paginas;
        private String portadaUrl;
        private String archivoUrl;
        private String categoria;            // género del título (Literatura, Historia...)
        private Integer anio;                // año de publicación (opcional)

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getFormato() { return formato; }
        public void setFormato(String formato) { this.formato = formato; }
        public String getTitulo() { return titulo; }
        public void setTitulo(String titulo) { this.titulo = titulo; }
        public String getIsbn() { return isbn; }
        public void setIsbn(String isbn) { this.isbn = isbn; }
        public Long getEditorialId() { return editorialId; }
        public void setEditorialId(Long editorialId) { this.editorialId = editorialId; }
        public List<Long> getAutores() { return autores; }
        public void setAutores(List<Long> autores) { this.autores = autores; }
        public Integer getPaginas() { return paginas; }
        public void setPaginas(Integer paginas) { this.paginas = paginas; }
        public String getPortadaUrl() { return portadaUrl; }
        public void setPortadaUrl(String portadaUrl) { this.portadaUrl = portadaUrl; }
        public String getArchivoUrl() { return archivoUrl; }
        public void setArchivoUrl(String archivoUrl) { this.archivoUrl = archivoUrl; }
        public String getCategoria() { return categoria; }
        public void setCategoria(String categoria) { this.categoria = categoria; }
        public Integer getAnio() { return anio; }
        public void setAnio(Integer anio) { this.anio = anio; }
    }
}