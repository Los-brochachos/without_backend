package com.without.without_backend.repositories.cisterna;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.without.without_backend.entities.cisterna.HistorialMantenimiento;

public interface HistorialMantenimientoRepository extends JpaRepository<HistorialMantenimiento, Integer>, com.without.without_backend.repositories.ListadoPaginable<HistorialMantenimiento> {

    @EntityGraph(attributePaths = {
            "falla",
            "falla.cisterna",
            "falla.tecnico"
    })
    List<HistorialMantenimiento> findByFalla_Cisterna_IdCisterna(
            Integer idCisterna
    );

    @Override
    @EntityGraph(attributePaths = {
            "falla",
            "falla.cisterna",
            "falla.tecnico"
    })
    List<HistorialMantenimiento> findAll();

    /**
     * Devuelve los historiales de mantenimiento registrados
     * dentro del rango de fecha y hora indicado.
     */
    @EntityGraph(attributePaths = {
            "falla",
            "falla.cisterna",
            "falla.tecnico"
    })
    List<HistorialMantenimiento> findByFechaGreaterThanEqualAndFechaLessThan(
            LocalDateTime inicio,
            LocalDateTime fin
    );

    @EntityGraph(attributePaths = {
            "falla",
            "falla.cisterna",
            "falla.tecnico"
    })
    List<HistorialMantenimiento> findByFalla_Cisterna_Nombre(
            String nombre
    );

    /** Indica si la falla tiene al menos un mantenimiento registrado (requisito para resolverla). */
    boolean existsByFalla_IdFalla(Integer idFalla);

    /** Analítica: mantenimientos de las fallas reportadas en el rango. */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"falla", "falla.cisterna"})
    List<HistorialMantenimiento> findByFalla_FechaHoraGreaterThanEqualAndFalla_FechaHoraLessThan(java.time.LocalDateTime desde, java.time.LocalDateTime hasta);

    /** Listado paginado: carga las relaciones en la misma consulta. */
    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"falla", "falla.cisterna", "falla.tecnico"})
    org.springframework.data.domain.Page<HistorialMantenimiento> findAll(org.springframework.data.jpa.domain.Specification<HistorialMantenimiento> filtro, org.springframework.data.domain.Pageable pagina);
}
