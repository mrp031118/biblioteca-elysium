package com.biblioteca.web.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.web.entity.Reserva;

public interface ReservaRepository extends JpaRepository<Reserva, Long> {

    List<Reserva> findByUsuarioIdAndEstadoIn(Long usuarioId, Collection<Reserva.Estado> estados);

    List<Reserva> findByLibroIdAndEstadoOrderByPosicionAsc(Long libroId, Reserva.Estado estado);
}
