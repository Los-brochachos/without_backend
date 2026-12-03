package com.without.without_backend.services.auth;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class IntentosLoginTest {
    private Instant ahora = Instant.parse("2026-12-02T10:00:00Z");
    private final IntentosLogin intentos = new IntentosLogin(new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return ahora; }
    });

    private void fallar(int veces, String correo, String ip) {
        for (int i = 0; i < veces; i++) intentos.fallo(correo, ip);
    }

    @Test void bloqueaAlQuintoFalloYSeLiberaEnQuinceMinutos() {
        fallar(4, "a@x.com", "1");
        assertEquals(0, intentos.segundosBloqueo("a@x.com", "1"));
        fallar(1, " A@X.com ", "1");
        assertEquals(900, intentos.segundosBloqueo("a@x.com", "1"));
        assertEquals(0, intentos.segundosBloqueo("a@x.com", "2"), "La persona real puede entrar desde su equipo");
        assertEquals(0, intentos.segundosBloqueo("b@x.com", "1"));
        ahora = ahora.plus(Duration.ofMinutes(15));
        assertEquals(0, intentos.segundosBloqueo("a@x.com", "1"));
        fallar(1, "a@x.com", "1");
        assertEquals(0, intentos.segundosBloqueo("a@x.com", "1"), "Tras la espera empieza de cero");
    }

    @Test void cambiarDeIpNoEvitaElLimiteDeLaCuenta() {
        for (int i = 0; i < 20; i++) intentos.fallo("a@x.com", "ip" + i);
        assertTrue(intentos.segundosBloqueo("a@x.com", "otra") > 0);
    }

    @Test void entrarBienReiniciaElConteo() {
        fallar(4, "a@x.com", "1");
        intentos.exito("a@x.com", "1");
        fallar(4, "a@x.com", "1");
        assertEquals(0, intentos.segundosBloqueo("a@x.com", "1"));
    }
}
