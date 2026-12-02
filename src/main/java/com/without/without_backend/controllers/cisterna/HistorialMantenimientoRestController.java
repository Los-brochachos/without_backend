package com.without.without_backend.controllers.cisterna;

import com.without.without_backend.dto.comun.PaginaResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.web.bind.annotation.RequestParam;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.without.without_backend.dto.cisterna.historialmantenimiento.HistorialMantenimientoRequest;
import com.without.without_backend.dto.cisterna.historialmantenimiento.HistorialMantenimientoResponse;
import com.without.without_backend.services.cisterna.HistorialMantenimientoService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Tag(name = "Historial de mantenimiento", description = "Mantenimientos realizados a las cisternas.")
@RequestMapping("/api/v1/historial")
@RequiredArgsConstructor
public class HistorialMantenimientoRestController {

    private final HistorialMantenimientoService service;

    @GetMapping
    public ResponseEntity<List<HistorialMantenimientoResponse>> listar() {
        return ResponseEntity.ok(service.listar());
    }

    @GetMapping("/cisterna/{idCisterna}")
    public ResponseEntity<List<HistorialMantenimientoResponse>> buscarPorCisterna(
            @PathVariable Integer idCisterna) {

        return ResponseEntity.ok(
                service.buscarPorCisterna(idCisterna)
        );
    }

    @GetMapping("/nombre/{nombre}")
    public ResponseEntity<List<HistorialMantenimientoResponse>> buscarPorNombreCisterna(
            @PathVariable String nombre) {

        return ResponseEntity.ok(
                service.buscarPorNombreCisterna(nombre)
        );
    }

    @GetMapping("/fecha/{fecha}")
    public ResponseEntity<List<HistorialMantenimientoResponse>> buscarPorFecha(
            @PathVariable LocalDate fecha) {

        return ResponseEntity.ok(
                service.buscarPorFecha(fecha)
        );
    }

    @PostMapping
    public ResponseEntity<HistorialMantenimientoResponse> crear(
            @Valid @RequestBody HistorialMantenimientoRequest request) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(service.crear(request));
    }

    @Operation(summary = "Listar mantenimientos paginados", description = "Roles: ADMIN, ANALISTA, TECNICO. q busca en N.º, cisterna, descripción, resultado y observaciones.")
    @ApiResponse(responseCode = "400", description = "pagina < 0 o tamanio fuera de 1..50", content = @Content)
    @GetMapping("/paginado")
    public ResponseEntity<PaginaResponse<HistorialMantenimientoResponse>> listarPaginado(
            @Parameter(description = "Número de página, empieza en 0", example = "0") @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Registros por página (1 a 50)", example = "10") @RequestParam(defaultValue = "10") int tamanio,
            @Parameter(description = "Texto a buscar, sin distinguir mayúsculas ni tildes (opcional)") @RequestParam(required = false) String q) {
        return ResponseEntity.ok(service.listarPaginado(pagina, tamanio, q));
    }
}
