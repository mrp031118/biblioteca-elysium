package com.biblioteca.web.dto;

/**
 * Datos del formulario "Registrar libro" (se vuelve a mostrar si hay un error).
 * Los archivos llegan aparte.
 */
public class LibroFormDto {

    private String formato = "FISICO"; // FISICO | EN_LINEA
    private String titulo;
    private String isbn;
    private String editorial;
    private String autores; // varios autores separados por coma
    private boolean anonimo; // true = "Autor Anónimo"
    private Integer paginas;
    private String categoria; // género del título (Literatura, Historia...)
    private Integer anio; // año de publicación (opcional)

    public String getFormato() {
        return formato;
    }

    public void setFormato(String formato) {
        this.formato = formato;
    }

    public String getTitulo() {
        return titulo;
    }

    public void setTitulo(String titulo) {
        this.titulo = titulo;
    }

    public String getIsbn() {
        return isbn;
    }

    public void setIsbn(String isbn) {
        this.isbn = isbn;
    }

    public String getEditorial() {
        return editorial;
    }

    public void setEditorial(String editorial) {
        this.editorial = editorial;
    }

    public String getAutores() {
        return autores;
    }

    public void setAutores(String autores) {
        this.autores = autores;
    }

    public boolean isAnonimo() {
        return anonimo;
    }

    public void setAnonimo(boolean anonimo) {
        this.anonimo = anonimo;
    }

    public Integer getPaginas() {
        return paginas;
    }

    public void setPaginas(Integer paginas) {
        this.paginas = paginas;
    }

    public String getCategoria() {
        return categoria;
    }

    public void setCategoria(String categoria) {
        this.categoria = categoria;
    }

    public Integer getAnio() {
        return anio;
    }

    public void setAnio(Integer anio) {
        this.anio = anio;
    }
}
