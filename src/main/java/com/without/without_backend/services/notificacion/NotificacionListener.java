package com.without.without_backend.services.notificacion;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Guarda las notificaciones DESPUÉS de confirmar la operación: si falla, la operación ya quedó bien y solo se registra en el log. */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificacionListener {

    private final NotificacionService service;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alConfirmar(EventoNotificacion evento) {
        try {
            Authentication actor = SecurityContextHolder.getContext().getAuthentication();
            service.guardar(evento, actor == null ? null : actor.getName());
        } catch (RuntimeException e) {
            log.error("No se guardó la notificación «{}»", evento.titulo(), e);
        }
    }
}
