package com.healthbiomedic.remisiones.config;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Bloqueo por intentos fallidos, estilo Facebook: por cuenta y por equipo, con esperas crecientes. */
class IntentosLoginTest {

    private static IntentosLogin.Fallo fallar(IntentosLogin i, String usuario, String ip, int veces) {
        IntentosLogin.Fallo f = null;
        for (int n = 0; n < veces; n++) {
            f = i.fallo(usuario, ip);
        }
        return f;
    }

    @Test
    void bloqueaSoloEseEquipoYAvisaUnaVez() {
        IntentosLogin i = new IntentosLogin();
        IntentosLogin.Fallo f = fallar(i, "Admin", "1.1.1.1", 4);
        assertEquals(1, f.quedan());
        f = i.fallo(" admin ", "1.1.1.1");
        assertEquals(0, f.quedan(), "el quinto fallo bloquea (sin importar mayúsculas/espacios)");
        assertTrue(f.primerBloqueo(), "el primer bloqueo dispara el aviso por correo");
        assertEquals(1, f.minutosBloqueo());
        assertTrue(i.minutosBloqueado("admin", "1.1.1.1") > 0);
        assertEquals(0, i.minutosBloqueado("admin", "2.2.2.2"), "el dueño sigue entrando desde su equipo");
    }

    @Test
    void laEsperaCrece() {
        IntentosLogin i = new IntentosLogin();
        assertEquals(1, fallar(i, "a", "ip", 5).minutosBloqueo());
        IntentosLogin.Fallo segundo = fallar(i, "a", "ip", 5);
        assertEquals(5, segundo.minutosBloqueo());
        assertFalse(segundo.primerBloqueo(), "no se vuelve a avisar");
        assertEquals(15, fallar(i, "a", "ip", 5).minutosBloqueo());
        assertEquals(60, fallar(i, "a", "ip", 5).minutosBloqueo());
        assertEquals(60, fallar(i, "a", "ip", 5).minutosBloqueo(), "tope de una hora");
    }

    @Test
    void entrarBienOCambiarLaClaveDesbloquea() {
        IntentosLogin i = new IntentosLogin();
        fallar(i, "a", "ip1", 5);
        fallar(i, "a", "ip2", 5);
        i.exito("a", "ip1");
        assertEquals(0, i.minutosBloqueado("a", "ip1"));
        assertTrue(i.minutosBloqueado("a", "ip2") > 0);
        i.desbloquearCuenta("A");
        assertEquals(0, i.minutosBloqueado("a", "ip2"));
    }

    @Test
    void limitePorIp() {
        IntentosLogin i = new IntentosLogin();
        for (int n = 0; n < 3; n++) assertTrue(i.permitir("login", "1.2.3.4", 3, Duration.ofHours(1)));
        assertFalse(i.permitir("login", "1.2.3.4", 3, Duration.ofHours(1)));
        assertTrue(i.permitir("login", "5.6.7.8", 3, Duration.ofHours(1)), "otra IP no se afecta");
    }
}
