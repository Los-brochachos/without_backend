package com.without.without_backend.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

/** Paginación con filtros resuelta en la base (la implementa Spring Data). Un solo método, para no heredar otros que no se usan. */
public interface ListadoPaginable<E> {
    Page<E> findAll(Specification<E> filtro, Pageable pagina);
}
