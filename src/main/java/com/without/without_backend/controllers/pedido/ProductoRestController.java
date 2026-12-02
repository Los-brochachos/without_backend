package com.without.without_backend.controllers.pedido;

import com.without.without_backend.dto.pedido.producto.ProductoPublicoResponse;

import com.without.without_backend.dto.comun.PaginaResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.web.bind.annotation.RequestParam;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.without.without_backend.dto.pedido.producto.ProductoCreateRequest;
import com.without.without_backend.dto.pedido.producto.ProductoResponse;
import com.without.without_backend.dto.pedido.producto.ProductoUpdateRequest;
import com.without.without_backend.services.pedido.ProductoService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Tag(name = "Productos", description = "Catálogo de gases industriales.")
@RequestMapping("/api/v1/productos")
@RequiredArgsConstructor
public class ProductoRestController {

    private final ProductoService productoService;

    @GetMapping
    public ResponseEntity<List<ProductoResponse>> listarTodos() {
        return ResponseEntity.ok(
                productoService.listarTodos()
        );
    }

    @GetMapping("/activos")
    public ResponseEntity<List<ProductoResponse>> listarActivos() {
        return ResponseEntity.ok(
                productoService.listarActivos()
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductoResponse> buscarPorId(
            @PathVariable Integer id) {

        return ResponseEntity.ok(
                productoService.buscarPorId(id)
        );
    }

    @GetMapping("/{id}/activo")
    public ResponseEntity<ProductoResponse> buscarActivoPorId(
            @PathVariable Integer id) {

        return ResponseEntity.ok(
                productoService.buscarActivoPorId(id)
        );
    }

    @PostMapping
    public ResponseEntity<ProductoResponse> crearProducto(
            @Valid @RequestBody ProductoCreateRequest request) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(productoService.crearProducto(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProductoResponse> actualizarProducto(
            @PathVariable Integer id,
            @Valid @RequestBody ProductoUpdateRequest request) {

        return ResponseEntity.ok(
                productoService.actualizarProducto(id, request)
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarProducto(
            @PathVariable Integer id) {

        productoService.eliminarProducto(id);

        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Listar productos paginados (todos)", description = "Roles: ADMIN, ANALISTA. q busca en nombre, tipo de gas y unidad de medida.")
    @ApiResponse(responseCode = "400", description = "pagina < 0 o tamanio fuera de 1..50", content = @Content)
    @GetMapping("/paginado")
    public ResponseEntity<PaginaResponse<ProductoResponse>> listarPaginado(
            @Parameter(description = "Número de página, empieza en 0", example = "0") @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Registros por página (1 a 50)", example = "10") @RequestParam(defaultValue = "10") int tamanio,
            @Parameter(description = "Texto a buscar, sin distinguir mayúsculas ni tildes (opcional)") @RequestParam(required = false) String q,
            @Parameter(description = "Filtrar por estado: ACTIVO o INACTIVO (opcional)") @RequestParam(required = false) String estado) {
        return ResponseEntity.ok(productoService.listarPaginado(false, pagina, tamanio, q, estado));
    }

    @Operation(summary = "Listar productos activos paginados", description = "Roles: ADMIN, ANALISTA, PROGRAMADOR, CLIENTE. q busca en nombre, tipo de gas y unidad de medida.")
    @ApiResponse(responseCode = "400", description = "pagina < 0 o tamanio fuera de 1..50", content = @Content)
    @GetMapping("/activos/paginado")
    public ResponseEntity<PaginaResponse<ProductoResponse>> listarActivosPaginado(
            @Parameter(description = "Número de página, empieza en 0", example = "0") @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Registros por página (1 a 50)", example = "10") @RequestParam(defaultValue = "10") int tamanio,
            @Parameter(description = "Texto a buscar, sin distinguir mayúsculas ni tildes (opcional)") @RequestParam(required = false) String q) {
        return ResponseEntity.ok(productoService.listarPaginado(true, pagina, tamanio, q, null));
    }

    @Operation(summary = "Catálogo público de productos",
        description = "Público (sin sesión): lo usa la página Productos del sitio. Solo productos activos y SIN precio.")
    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @GetMapping("/publicos")
    public ResponseEntity<List<ProductoPublicoResponse>> catalogoPublico() {
        return ResponseEntity.ok(productoService.catalogoPublico());
    }
}
