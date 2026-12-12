package com.healthbiomedic.remisiones.config;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Freno contra quien intenta adivinar contraseñas:
 * - después de 5 intentos fallidos seguidos para el mismo usuario, se bloquea 15 minutos;
 * - además, cada IP tiene un tope de intentos de login y de solicitudes de cuenta por hora.
 * Se guarda en memoria (al reiniciar la app se limpia), suficiente para este tamaño de sistema.
 */
@Component
public class IntentosLogin {

    public static final int MAX_INTENTOS = 5;
    public static final Duration BLOQUEO = Duration.ofMinutes(15);

    private record Estado(int fallos, Instant bloqueadoHasta) { }

    private final Map<String, Estado> estados = new ConcurrentHashMap<>();

    private static String clave(String usuario) {
        return usuario == null ? "" : usuario.trim().toLowerCase(Locale.ROOT);
    }

    /** Minutos que faltan para poder intentar de nuevo; 0 si no está bloqueado. */
    public long minutosBloqueado(String usuario) {
        Estado e = estados.get(clave(usuario));
        if (e == null || e.bloqueadoHasta() == null) {
            return 0;
        }
        Duration falta = Duration.between(Instant.now(), e.bloqueadoHasta());
        if (falta.isNegative() || falta.isZero()) {
            estados.remove(clave(usuario));
            return 0;
        }
        return Math.max(1, (falta.toSeconds() + 59) / 60);
    }

    /** Registra un fallo. Devuelve cuántos intentos le quedan (0 = quedó bloqueado). */
    public int fallo(String usuario) {
        Estado e = estados.merge(clave(usuario), new Estado(1, null),
                (viejo, nuevo) -> new Estado(viejo.fallos() + 1, null));
        if (e.fallos() >= MAX_INTENTOS) {
            estados.put(clave(usuario), new Estado(e.fallos(), Instant.now().plus(BLOQUEO)));
            return 0;
        }
        return MAX_INTENTOS - e.fallos();
    }

    public void exito(String usuario) {
        estados.remove(clave(usuario));
    }

    // ---------- Límite por dirección IP ----------
    // Evita que desde un mismo equipo se prueben muchas contraseñas con usuarios distintos
    // o se envíen cientos de solicitudes de cuenta.

    private record Ventana(int cuenta, Instant inicio) { }

    private final Map<String, Ventana> porIp = new ConcurrentHashMap<>();

    /**
     * Cuenta un evento ("login", "registro"...) desde una IP.
     * Devuelve false si ya superó "max" eventos dentro de la ventana de tiempo.
     */
    public boolean permitir(String tipo, String ip, int max, Duration ventana) {
        Instant ahora = Instant.now();
        if (porIp.size() > 10_000) {
            porIp.entrySet().removeIf(en -> en.getValue().inicio().plus(Duration.ofHours(2)).isBefore(ahora));
        }
        Ventana v = porIp.compute(tipo + "|" + ip, (k, viejo) ->
                viejo == null || viejo.inicio().plus(ventana).isBefore(ahora)
                        ? new Ventana(1, ahora)
                        : new Ventana(viejo.cuenta() + 1, viejo.inicio()));
        return v.cuenta() <= max;
    }
}
