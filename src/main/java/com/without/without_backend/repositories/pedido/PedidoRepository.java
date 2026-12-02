package com.without.without_backend.repositories.pedido;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.without.without_backend.entities.pedido.Pedido;
import com.without.without_backend.utils.pedido.EstadoPedido;

public interface PedidoRepository extends JpaRepository<Pedido, Integer> {

    @Override
    @EntityGraph(attributePaths = "cliente")
    List<Pedido> findAll();

    List<Pedido> findByClienteIdCliente(Integer idCliente);

    /** Analítica: pedidos registrados en un rango, con cliente, detalles y productos en una sola consulta. */
    @EntityGraph(attributePaths = {"cliente", "detalles", "detalles.producto"})
    List<Pedido> findByFechaRegistroBetween(java.time.LocalDate desde, java.time.LocalDate hasta);

    /**
     * Búsqueda paginada en la base de datos: N.º de pedido, razón social del cliente o prioridad (patrón LIKE ya en minúsculas),
     * con filtros opcionales de cliente (mis pedidos) y estado. Spring Data agrega LIMIT/OFFSET; el COUNT es explícito.
     */
    @EntityGraph(attributePaths = "cliente")
    @Query(value = """
        select p from Pedido p join p.cliente c
        where (:idCliente is null or c.idCliente = :idCliente)
          and (:estado is null or p.estado = :estado)
          and (lower(c.razonSocial) like :patron escape '\\' or cast(p.idPedido as String) like :patron escape '\\'
               or lower(cast(p.prioridad as String)) like :patron escape '\\')
        """,
        countQuery = """
        select count(p) from Pedido p join p.cliente c
        where (:idCliente is null or c.idCliente = :idCliente)
          and (:estado is null or p.estado = :estado)
          and (lower(c.razonSocial) like :patron escape '\\' or cast(p.idPedido as String) like :patron escape '\\'
               or lower(cast(p.prioridad as String)) like :patron escape '\\')
        """)
    Page<Pedido> buscarPaginado(@Param("idCliente") Integer idCliente, @Param("estado") EstadoPedido estado,
            @Param("patron") String patron, Pageable pageable);

    // ===== Paginación (LIMIT/OFFSET y COUNT los genera Spring Data) =====
    @Override
    @EntityGraph(attributePaths = "cliente")
    Page<Pedido> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "cliente")
    Page<Pedido> findByEstado(EstadoPedido estado, Pageable pageable);

    @EntityGraph(attributePaths = "cliente")
    Page<Pedido> findByClienteIdCliente(Integer idCliente, Pageable pageable);

    @EntityGraph(attributePaths = "cliente")
    Page<Pedido> findByClienteIdClienteAndEstado(Integer idCliente, EstadoPedido estado, Pageable pageable);

    Optional<Pedido> findByIdPedidoAndClienteIdCliente(
            Integer idPedido,
            Integer idCliente
    );
}
