package com.healthbiomedic.remisiones.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

/** Avisa una sola vez tras varias fallas seguidas, y otra vez cuando vuelve. */
class VigilanciaServiceTest {

    @Test
    void avisaUnaVezYCuandoVuelve() {
        NotificacionService avisos = mock(NotificacionService.class);
        VigilanciaService v = new VigilanciaService(avisos, true, "https://app.ejemplo.com/");
        v.registrar("caído");
        v.registrar("caído");
        verify(avisos, never()).sinAccesoPublico(anyString(), any(), anyBoolean());
        v.registrar("caído");
        v.registrar("caído");
        verify(avisos, times(1)).sinAccesoPublico("https://app.ejemplo.com", "caído", false);
        v.registrar(null);
        verify(avisos, times(1)).sinAccesoPublico(eq("https://app.ejemplo.com"), any(), eq(true));
    }

    @Test
    void unaFallaSueltaNoAvisa() {
        NotificacionService avisos = mock(NotificacionService.class);
        VigilanciaService v = new VigilanciaService(avisos, true, "https://app.ejemplo.com");
        v.registrar("caído");
        v.registrar(null);
        verify(avisos, never()).sinAccesoPublico(anyString(), any(), anyBoolean());
    }
}
