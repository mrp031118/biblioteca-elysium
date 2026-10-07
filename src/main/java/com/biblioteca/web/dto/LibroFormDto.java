package com.biblioteca.web.dto;

import java.util.List;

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
    private Long editorialId; // editorial elegida de la lista (0 = «agregar una nueva»: se usa el campo
                              // editorial)
    private List<Long> autorIds; // autores marcados en la lista (los que ya existen en la base)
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

    public Long getEditorialId() {
        return editorialId;
    }

    public void setEditorialId(Long editorialId) {
        this.editorialId = editorialId;
    }

    public List<Long> getAutorIds() {
        return autorIds;
    }

    public void setAutorIds(List<Long> autorIds) {
        this.autorIds = autorIds;
    }
}
