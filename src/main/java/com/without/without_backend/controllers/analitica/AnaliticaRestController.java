package com.without.without_backend.controllers.analitica;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse;
import com.without.without_backend.dto.analitica.TableroResponse;
import com.without.without_backend.services.analitica.AnaliticaService;
import com.without.without_backend.services.analitica.TableroService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/analitica")
@Tag(name = "Analítica", description = "Indicadores y gráficos para la toma de decisiones (solo lectura).")
public class AnaliticaRestController {

    private final AnaliticaService service;
    private final TableroService tablero;

    @Operation(summary = "Analítica de pedidos",
        description = "Roles: ADMIN, ANALISTA. Indicadores con variación frente al periodo anterior, tendencia (por día, semana o mes "
            + "según la duración), pronóstico por regresión lineal, embudo de estados, prioridades, ranking de productos y clientes, "
            + "mapa de calor (día × hora de recepción), tiempos por etapa y hallazgos automáticos. Por defecto, los últimos 90 días.")
    @ApiResponse(responseCode = "400", description = "desde posterior a hasta o periodo mayor a 3 años", content = @Content)
    @GetMapping("/pedidos")
    public ResponseEntity<AnaliticaPedidosResponse> pedidos(
            @Parameter(description = "Fecha inicial (yyyy-MM-dd), opcional", example = "2026-09-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @Parameter(description = "Fecha final (yyyy-MM-dd), opcional; por defecto hoy", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok(service.pedidos(desde, hasta));
    }

    @Operation(summary = "Analítica de atenciones",
        description = "Roles: ADMIN, ANALISTA. Por fecha programada: puntualidad (15 min de tolerancia), retraso, duración, cancelación, "
            + "vencidas, carga de conductores y cisternas, mapa de calor y hallazgos. Por defecto, los últimos 90 días.")
    @GetMapping("/atenciones")
    public ResponseEntity<TableroResponse> atenciones(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok(tablero.atenciones(desde, hasta));
    }

    @Operation(summary = "Analítica de fallas y mantenimiento",
        description = "Roles: ADMIN, ANALISTA. Por fecha de reporte: abiertas, resueltas, MTTR, MTBF, costo, cisternas críticas, "
            + "técnicos, mapa de calor y hallazgos. Por defecto, los últimos 90 días.")
    @GetMapping("/fallas")
    public ResponseEntity<TableroResponse> fallas(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok(tablero.fallas(desde, hasta));
    }
}
