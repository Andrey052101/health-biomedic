package com.healthbiomedic.remisiones.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Cada 10 minutos la app intenta abrirse a sí misma por su dirección pública (app.url-publica).
 * Si falla 3 veces seguidas (unos 30 minutos) manda UN correo a la administración, y otro cuando vuelve.
 * Detecta caídas del túnel, del internet o del dominio. Si el equipo entero se apaga, nadie puede avisar
 * desde adentro: para eso conviene además un monitor externo gratuito (por ejemplo UptimeRobot).
 */
@Service
public class VigilanciaService {

    private static final Logger log = LoggerFactory.getLogger(VigilanciaService.class);
    static final int FALLOS_PARA_AVISAR = 3;

    private final NotificacionService avisos;
    private final boolean activo;
    private final String direccion;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NEVER).build();

    private int fallosSeguidos;
    private boolean avisado;

    public VigilanciaService(NotificacionService avisos,
                             @Value("${app.vigilancia.activo:true}") boolean activo,
                             @Value("${app.url-publica:}") String direccion) {
        this.avisos = avisos;
        this.direccion = direccion == null ? "" : direccion.trim().replaceAll("/+$", "");
        this.activo = activo && this.direccion.startsWith("https://");
    }

    @Scheduled(initialDelayString = "PT5M", fixedDelayString = "${app.vigilancia.cada:PT10M}")
    public void revisar() {
        if (!activo) {
            return;
        }
        String motivo = null;
        try {
            HttpResponse<Void> r = http.send(HttpRequest.newBuilder(URI.create(direccion + "/login"))
                    .timeout(Duration.ofSeconds(30)).GET().build(), HttpResponse.BodyHandlers.discarding());
            if (r.statusCode() != 200) {
                motivo = "respondió con el código " + r.statusCode();
            }
        } catch (Exception e) {
            motivo = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
        }
        registrar(motivo);
    }

    /** null = funcionó. Separado de la red para poder probarlo. */
    synchronized void registrar(String motivo) {
        if (motivo == null) {
            if (avisado) {
                log.info("La dirección pública volvió a responder.");
                avisos.sinAccesoPublico(direccion, null, true);
            }
            fallosSeguidos = 0;
            avisado = false;
            return;
        }
        fallosSeguidos++;
        log.warn("La dirección pública no respondió ({} seguidas): {}", fallosSeguidos, motivo);
        if (fallosSeguidos >= FALLOS_PARA_AVISAR && !avisado) {
            avisado = true;
            avisos.sinAccesoPublico(direccion, motivo, false);
        }
    }
}
