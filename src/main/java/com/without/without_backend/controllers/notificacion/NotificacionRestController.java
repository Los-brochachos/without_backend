package com.without.without_backend.controllers.notificacion;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.without.without_backend.dto.notificacion.NotificacionResponse;
import com.without.without_backend.services.notificacion.NotificacionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/notificaciones")
@Tag(name = "Notificaciones", description = "Avisos personales del usuario autenticado (cualquier rol). El correo sale del JWT: nadie ve las de otra persona.")
public class NotificacionRestController {

    private final NotificacionService service;

    @Operation(summary = "Mis últimas 30 notificaciones")
    @GetMapping
    public ResponseEntity<List<NotificacionResponse>> listar(@Parameter(hidden = true) Authentication auth) {
        return ResponseEntity.ok(service.listar(auth.getName()));
    }

    @Operation(summary = "Cantidad de notificaciones sin leer")
    @GetMapping("/pendientes")
    public ResponseEntity<Map<String, Long>> pendientes(@Parameter(hidden = true) Authentication auth) {
        return ResponseEntity.ok(Map.of("total", service.pendientes(auth.getName())));
    }

    @Operation(summary = "Marcar una como leída")
    @PatchMapping("/{id}/leida")
    public ResponseEntity<Void> marcarLeida(@PathVariable Integer id, @Parameter(hidden = true) Authentication auth) {
        service.marcarLeida(id, auth.getName());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Marcar todas como leídas")
    @PatchMapping("/leidas")
    public ResponseEntity<Void> marcarTodas(@Parameter(hidden = true) Authentication auth) {
        service.marcarTodas(auth.getName());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Borrar las leídas")
    @DeleteMapping("/leidas")
    public ResponseEntity<Void> borrarLeidas(@Parameter(hidden = true) Authentication auth) {
        service.borrarLeidas(auth.getName());
        return ResponseEntity.noContent().build();
    }
}
