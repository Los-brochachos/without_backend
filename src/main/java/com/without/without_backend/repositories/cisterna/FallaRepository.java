package com.without.without_backend.repositories.cisterna;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.without.without_backend.entities.cisterna.Falla;

public interface FallaRepository extends JpaRepository<Falla, Integer>, com.without.without_backend.repositories.ListadoPaginable<Falla>{
   @EntityGraph(attributePaths = {"cisterna", "tecnico"})
    List<Falla> findByCisterna_IdCisterna(Integer idCisterna);

    @Override
    @EntityGraph(attributePaths = {"cisterna", "tecnico"})
    List<Falla> findAll();

    /** Analítica: fallas reportadas en el rango. */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"cisterna", "tecnico", "tecnico.trabajador"})
    List<Falla> findByFechaHoraGreaterThanEqualAndFechaHoraLessThan(java.time.LocalDateTime desde, java.time.LocalDateTime hasta);

    /** Listado paginado: carga las relaciones en la misma consulta. */
    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"cisterna", "tecnico"})
    org.springframework.data.domain.Page<Falla> findAll(org.springframework.data.jpa.domain.Specification<Falla> filtro, org.springframework.data.domain.Pageable pagina);
}
