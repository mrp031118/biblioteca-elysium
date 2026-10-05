package com.biblioteca.web.repository;


import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Autor;

public interface AutorRepository extends JpaRepository<Autor, Long> {}
