package com.biblioteca.web.repository;


import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Editorial;

public interface EditorialRepository extends JpaRepository<Editorial, Long> {}
