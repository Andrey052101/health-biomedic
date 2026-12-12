package com.healthbiomedic.remisiones.config;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Freno contra quien intenta adivinar contraseñas, parecido a como lo hace Facebook:
 * - El bloqueo es por cuenta Y por equipo (IP). Si alguien falla desde su equipo, solo ese equipo
 *   queda en espera; el dueño de la cuenta puede seguir entrando desde el suyo.
 * - Cada 5 fallos seguidos la espera crece: 1, 5, 15 y 60 minutos.
 * - Al primer bloqueo de una cuenta se le avisa al dueño por correo (ver LoginController).
 * - Además, cada IP tiene un tope de intentos y de solicitudes de cuenta por hora.
 * Se guarda en memoria (al reiniciar la app se limpia), suficiente para este tamaño de sistema.
 */
@Component
public class IntentosLogin {

    public static final int MAX_INTENTOS = 5;
    /** Espera según cuántas veces se ha bloqueado ese equipo para esa cuenta. */
    static final Duration[] ESPERAS = {
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15), Duration.ofMinutes(60)};
    /** Si pasa un día sin fallos, se olvida el historial. */
    private static final Duration OLVIDO = Duration.ofHours(24);

    private record Estado(int fallos, int bloqueos, Instant bloqueadoHasta, Instant ultimoFallo) { }

    /** Resultado de un intento fallido. */
    public record Fallo(int quedan, long minutosBloqueo, boolean primerBloqueo) { }

    private final Map<String, Estado> estados = new ConcurrentHashMap<>();

    private static String usuarioNorm(String usuario) {
        return usuario == null ? "" : usuario.trim().toLowerCase(Locale.ROOT);
    }

    private static String clave(String usuario, String ip) {
        return usuarioNorm(usuario) + "|" + (ip == null ? "" : ip);
    }

    /** Minutos que faltan para que ese equipo pueda intentar de nuevo con esa cuenta; 0 si no está bloqueado. */
    public long minutosBloqueado(String usuario, String ip) {
        Estado e = estados.get(clave(usuario, ip));
        if (e == null || e.bloqueadoHasta() == null) {
            return 0;
        }
        Duration falta = Duration.between(Instant.now(), e.bloqueadoHasta());
        if (falta.isNegative() || falta.isZero()) {
            return 0;
        }
        return Math.max(1, (falta.toSeconds() + 59) / 60);
    }

    /** Registra un fallo de ese equipo con esa cuenta. */
    public Fallo fallo(String usuario, String ip) {
        Instant ahora = Instant.now();
        limpiar(ahora);
        Estado e = estados.compute(clave(usuario, ip), (k, viejo) -> {
            if (viejo == null || viejo.ultimoFallo().plus(OLVIDO).isBefore(ahora)) {
                return new Estado(1, 0, null, ahora);
            }
            int fallos = viejo.fallos() + 1;
            if (fallos >= MAX_INTENTOS) {
                Duration espera = ESPERAS[Math.min(viejo.bloqueos(), ESPERAS.length - 1)];
                return new Estado(0, viejo.bloqueos() + 1, ahora.plus(espera), ahora);
            }
            return new Estado(fallos, viejo.bloqueos(), null, ahora);
        });
        if (e.bloqueadoHasta() != null && e.fallos() == 0) {
            return new Fallo(0, minutosBloqueado(usuario, ip), e.bloqueos() == 1);
        }
        return new Fallo(MAX_INTENTOS - e.fallos(), 0, false);
    }

    /** Entró bien desde ese equipo: se borra su historial con esa cuenta. */
    public void exito(String usuario, String ip) {
        estados.remove(clave(usuario, ip));
    }

    /** La persona cambió su contraseña: se desbloquea la cuenta en todos los equipos. */
    public void desbloquearCuenta(String usuario) {
        String prefijo = usuarioNorm(usuario) + "|";
        estados.keySet().removeIf(k -> k.startsWith(prefijo));
    }

    private void limpiar(Instant ahora) {
        if (estados.size() > 10_000) {
            estados.entrySet().removeIf(en -> en.getValue().ultimoFallo().plus(OLVIDO).isBefore(ahora));
        }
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
