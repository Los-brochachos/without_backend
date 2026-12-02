package com.without.without_backend.dto.pedido.producto;

/**
 * Producto para la página pública de Productos (sin sesión).
 * No incluye el precio: en el sitio público se solicita una cotización; el precio lo ven los clientes registrados.
 */
public record ProductoPublicoResponse(
    Integer idProducto,
    String nombre,
    String tipoGas,
    String unidadMedida,
    /** Ruta de la foto en WebP (GET /api/v1/imagenes/{id}) o null. */
    String imagenUrl
) {}
