package com.without.without_backend.services.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Límite de intentos de inicio de sesión (contra fuerza bruta).
 * - 5 fallos de una cuenta desde el mismo origen, o 20 desde cualquiera, en 15 min: espera de 15 min.
 * - El segundo límite cubre a quien cambia de IP; es más alto para que un tercero no bloquee fácilmente a otra persona.
 * - Cuenta igual los correos inexistentes: la respuesta no revela qué cuentas existen.
 * En memoria: se reinicia con el servidor y vale para una sola instancia (el caso de este despliegue).
 */
@Component
public class IntentosLogin {

    static final int MAX_ORIGEN = 5;
    static final int MAX_CUENTA = 20;
    static final Duration ESPERA = Duration.ofMinutes(15);
    private static final int MAX_REGISTROS = 10_000;

    private record Registro(int fallos, Instant vence) {}

    private final Map<String, Registro> registros = new ConcurrentHashMap<>();
    private final Clock reloj;

    public IntentosLogin() {
        this(Clock.systemUTC());
    }

    IntentosLogin(Clock reloj) {
        this.reloj = reloj;
    }

    /** Segundos que faltan para volver a intentar; 0 si puede. */
    public long segundosBloqueo(String correo, String ip) {
        return Math.max(restante(origen(correo, ip), MAX_ORIGEN), restante(cuenta(correo), MAX_CUENTA));
    }

    public void fallo(String correo, String ip) {
        if (registros.size() >= MAX_REGISTROS) registros.values().removeIf(r -> !r.vence().isAfter(reloj.instant()));
        sumar(origen(correo, ip));
        sumar(cuenta(correo));
    }

    public void exito(String correo, String ip) {
        registros.remove(origen(correo, ip));
        registros.remove(cuenta(correo));
    }

    private void sumar(String clave) {
        Instant ahora = reloj.instant();
        // Cada fallo reinicia la ventana; los intentos durante el bloqueo no llegan aquí, así que no lo alargan.
        registros.merge(clave, new Registro(1, ahora.plus(ESPERA)),
            (previo, nuevo) -> previo.vence().isAfter(ahora) ? new Registro(previo.fallos() + 1, nuevo.vence()) : nuevo);
    }

    private long restante(String clave, int maximo) {
        Registro r = registros.get(clave);
        if (r == null || r.fallos() < maximo) return 0;
        long ms = Duration.between(reloj.instant(), r.vence()).toMillis();
        return ms <= 0 ? 0 : (ms + 999) / 1000;
    }

    private static String origen(String correo, String ip) {
        return cuenta(correo) + "|" + ip;
    }

    private static String cuenta(String correo) {
        return correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);
    }
}
