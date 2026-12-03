package com.without.without_backend.repositories.atencion;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.without.without_backend.entities.atencion.Atencion;
import com.without.without_backend.utils.atencion.EstadoAtencion;

public interface AtencionRepository extends JpaRepository<Atencion, Integer>, com.without.without_backend.repositories.ListadoPaginable<Atencion> {
    boolean existsByConductor_IdTrabajadorAndEstado(Integer idConductor, EstadoAtencion estado);

    List<Atencion> findByConductor_Trabajador_Usuario_Correo(String correo);

    Optional<Atencion> findByIdAtencionAndConductor_Trabajador_Usuario_Correo(Integer id, String correo);

    List<Atencion> findByPedido_Cliente_Usuario_Correo(String correo);

    List<Atencion> findByEstado(EstadoAtencion estado);

    List<Atencion> findByPedidoIdPedido(Integer idPedido);

    Optional<Atencion> findByIdAtencionAndEstado(
            Integer idAtencion,
            EstadoAtencion estado
    );

    List<Atencion> findByConductor_IdTrabajador(Integer idTrabajador);

    List<Atencion> findByCisterna_IdCisterna(Integer idCisterna);

    List<Atencion> findByProgramador_IdTrabajador(Integer idTrabajador);

    /** Analítica: atenciones programadas en el rango. */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"conductor", "conductor.trabajador", "cisterna"})
    List<Atencion> findByFechaInicioProgramadaGreaterThanEqualAndFechaInicioProgramadaLessThan(java.time.LocalDateTime desde, java.time.LocalDateTime hasta);

    /** Listado paginado: carga las relaciones en la misma consulta. */
    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"pedido", "pedido.cliente", "conductor", "conductor.trabajador", "cisterna"})
    org.springframework.data.domain.Page<Atencion> findAll(org.springframework.data.jpa.domain.Specification<Atencion> filtro, org.springframework.data.domain.Pageable pagina);
}
