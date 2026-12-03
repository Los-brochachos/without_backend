package com.without.without_backend.dto.notificacion;

import java.time.LocalDateTime;

public record NotificacionResponse(Integer idNotificacion, String tipo, String titulo, String mensaje, String ruta,
    boolean leida, LocalDateTime fecha) {}
