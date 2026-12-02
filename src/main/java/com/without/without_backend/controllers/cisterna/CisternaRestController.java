package com.without.without_backend.controllers.cisterna;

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

import com.without.without_backend.dto.cisterna.cisterna.CisternaRequest;
import com.without.without_backend.dto.cisterna.cisterna.CisternaResponse;
import com.without.without_backend.dto.cisterna.cisterna.EditarCisternaRequest;
import com.without.without_backend.dto.cisterna.cisterna.EliminarCisternaRequest;
import com.without.without_backend.services.cisterna.CisternaService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Tag(name = "Cisternas", description = "Flota de cisternas de transporte.")
@RequestMapping("/api/v1/cisternas")
@RequiredArgsConstructor
public class CisternaRestController {

    private final CisternaService service;

    // LISTAR TODAS
    @GetMapping
    public ResponseEntity<List<CisternaResponse>> listar() {
        return ResponseEntity.ok(service.listar());
    }

    // LISTAR ACTIVAS
    @GetMapping("/activas")
    public ResponseEntity<List<CisternaResponse>> listarActivas() {
        return ResponseEntity.ok(service.listarActivas());
    }

    // BUSCAR POR ID
    @GetMapping("/{id}")
    public ResponseEntity<CisternaResponse> buscarPorId(
            @PathVariable Integer id) {

        return ResponseEntity.ok(
                service.buscarPorId(id)
        );
    }

    // BUSCAR ACTIVA POR ID
    @GetMapping("/{id}/activa")
    public ResponseEntity<CisternaResponse> buscarActivaPorId(
            @PathVariable Integer id) {

        return ResponseEntity.ok(
                service.buscarActivaPorId(id)
        );
    }

    // BUSCAR POR PLACA
    @GetMapping("/placa/{placa}")
    public ResponseEntity<CisternaResponse> buscarPorPlaca(
            @PathVariable String placa) {

        return ResponseEntity.ok(
                service.buscarPorPlaca(placa)
        );
    }

    // BUSCAR POR NOMBRE
    @GetMapping("/nombre/{nombre}")
    public ResponseEntity<CisternaResponse> buscarPorNombre(
            @PathVariable String nombre) {

        return ResponseEntity.ok(
                service.buscarPorNombre(nombre)
        );
    }

    // CREAR
    @PostMapping
    public ResponseEntity<CisternaResponse> crear(
            @Valid @RequestBody CisternaRequest request) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(service.crear(request));
    }

    // EDITAR
    @PutMapping
    public ResponseEntity<CisternaResponse> editar(
            @Valid @RequestBody EditarCisternaRequest request) {

        return ResponseEntity.ok(
                service.editar(request)
        );
    }

    // DESACTIVAR
    @DeleteMapping
    public ResponseEntity<CisternaResponse> eliminar(
            @Valid @RequestBody EliminarCisternaRequest request) {

        return ResponseEntity.ok(
                service.eliminar(request)
        );
    }

    @Operation(summary = "Listar cisternas paginadas (todas)", description = "Roles: ADMIN, ANALISTA. q busca en N.º, nombre y placa.")
    @ApiResponse(responseCode = "400", description = "pagina < 0 o tamanio fuera de 1..50", content = @Content)
    @GetMapping("/paginado")
    public ResponseEntity<PaginaResponse<CisternaResponse>> listarPaginado(
            @Parameter(description = "Número de página, empieza en 0", example = "0") @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Registros por página (1 a 50)", example = "10") @RequestParam(defaultValue = "10") int tamanio,
            @Parameter(description = "Texto a buscar, sin distinguir mayúsculas ni tildes (opcional)") @RequestParam(required = false) String q,
            @Parameter(description = "Filtrar por estado: ACTIVO o INACTIVO (opcional)") @RequestParam(required = false) String estado) {
        return ResponseEntity.ok(service.listarPaginado(false, pagina, tamanio, q, estado));
    }

    @Operation(summary = "Listar cisternas activas paginadas", description = "Roles: ADMIN, ANALISTA, PROGRAMADOR, TECNICO. q busca en N.º, nombre y placa.")
    @ApiResponse(responseCode = "400", description = "pagina < 0 o tamanio fuera de 1..50", content = @Content)
    @GetMapping("/activas/paginado")
    public ResponseEntity<PaginaResponse<CisternaResponse>> listarActivasPaginado(
            @Parameter(description = "Número de página, empieza en 0", example = "0") @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Registros por página (1 a 50)", example = "10") @RequestParam(defaultValue = "10") int tamanio,
            @Parameter(description = "Texto a buscar, sin distinguir mayúsculas ni tildes (opcional)") @RequestParam(required = false) String q) {
        return ResponseEntity.ok(service.listarPaginado(true, pagina, tamanio, q, null));
    }
}
