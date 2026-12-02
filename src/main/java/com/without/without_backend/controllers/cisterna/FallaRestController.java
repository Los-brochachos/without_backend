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
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.without.without_backend.dto.cisterna.falla.CambiarEstadoFallaRequest;
import com.without.without_backend.dto.cisterna.falla.FallaRequest;
import com.without.without_backend.dto.cisterna.falla.FallaResponse;
import com.without.without_backend.services.cisterna.FallaService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Tag(name = "Fallas", description = "Fallas de cisternas registradas por técnicos.")
@RequestMapping("/api/v1/fallas")
@RequiredArgsConstructor
public class FallaRestController {

    private final FallaService service;

    @GetMapping
    public ResponseEntity<List<FallaResponse>> listar() {
        return ResponseEntity.ok(service.listar());
    }

    @GetMapping("/cisterna/{idCisterna}")
    public ResponseEntity<List<FallaResponse>> listarPorCisterna(
            @PathVariable Integer idCisterna) {

        return ResponseEntity.ok(
                service.findByCisternaId(idCisterna)
        );
    }

    @PostMapping
    public ResponseEntity<FallaResponse> crear(
            @Valid @RequestBody FallaRequest request,
            Authentication authentication) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(service.crear(
                        request,
                        authentication.getName()
                ));
    }

    @PatchMapping("/estado")
    public ResponseEntity<FallaResponse> cambiarEstado(
            @Valid @RequestBody CambiarEstadoFallaRequest request) {

        return ResponseEntity.ok(
                service.cambiarEstado(request)
        );
    }

    @Operation(summary = "Listar fallas paginadas", description = "Roles: ADMIN, ANALISTA, TECNICO. q busca en N.º de falla, N.º de cisterna y descripción.")
    @ApiResponse(responseCode = "400", description = "pagina < 0 o tamanio fuera de 1..50", content = @Content)
    @GetMapping("/paginado")
    public ResponseEntity<PaginaResponse<FallaResponse>> listarPaginado(
            @Parameter(description = "Número de página, empieza en 0", example = "0") @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Registros por página (1 a 50)", example = "10") @RequestParam(defaultValue = "10") int tamanio,
            @Parameter(description = "Texto a buscar, sin distinguir mayúsculas ni tildes (opcional)") @RequestParam(required = false) String q,
            @Parameter(description = "Filtrar por estado: PENDIENTE, EN_REPARACION o RESUELTA (opcional)") @RequestParam(required = false) String estado) {
        return ResponseEntity.ok(service.listarPaginado(pagina, tamanio, q, estado));
    }

    @Operation(summary = "Resumen de fallas por estado", description = "Roles: ADMIN, ANALISTA, TECNICO. Cantidad de fallas en cada estado (incluye los que tienen 0).")
    @GetMapping("/resumen")
    public ResponseEntity<java.util.Map<String, Long>> resumen() {
        return ResponseEntity.ok(service.resumenPorEstado());
    }
}
