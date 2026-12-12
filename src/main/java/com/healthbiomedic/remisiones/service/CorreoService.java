package com.healthbiomedic.remisiones.service;

import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import jakarta.mail.internet.MimeMessage;

/**
 * Envía los correos de la plataforma con el diseño de Health Biomedic.
 * Se envían en segundo plano para que la página no espere al servidor de correo.
 * Si spring.mail.* no está configurado, el correo no se envía y solo queda una nota en el registro
 * (sin el contenido: los enlaces de recuperación nunca se escriben en el registro).
 * Al arrancar se prueba la conexión con el servidor de correo; el resultado se muestra al super admin.
 */
@Service
public class CorreoService {

    private static final Logger log = LoggerFactory.getLogger(CorreoService.class);

    private final ObjectProvider<JavaMailSender> correo;
    private final String remitente;
    private final String urlPublica;
    private final String telefono;

    /** Resultado de la última prueba de conexión: null = sin probar, "" = funciona, otro = problema. */
    private volatile String problema;

    public CorreoService(ObjectProvider<JavaMailSender> correo,
                         @Value("${spring.mail.username:}") String remitente,
                         @Value("${app.url-publica:https://app.healthbiomedic.com}") String urlPublica,
                         @Value("${empresa.telefono:}") String telefono) {
        this.correo = correo;
        this.remitente = remitente;
        this.urlPublica = urlPublica.replaceAll("/+$", "");
        this.telefono = telefono;
    }

    public boolean configurado() {
        return correo.getIfAvailable() != null && !remitente.isBlank();
    }

    /** Problema del correo para mostrar al administrador, o null si funciona (o aún no se ha probado). */
    public String getProblema() {
        if (!configurado()) {
            return "El envío de correos no está configurado: los enlaces para recuperar la contraseña, "
                    + "los avisos de solicitudes y los recordatorios no se están enviando.";
        }
        return problema == null || problema.isEmpty() ? null : problema;
    }

    /** Al arrancar, prueba en segundo plano que el usuario y la clave del correo funcionen. */
    @EventListener(ApplicationReadyEvent.class)
    public void probarConexion() {
        if (!configurado()) {
            log.warn("CORREO NO CONFIGURADO: no se enviarán correos (recuperar contraseña, avisos, recordatorios). "
                    + "Configura spring.mail.* en application-local.properties.");
            return;
        }
        if (!(correo.getIfAvailable() instanceof JavaMailSenderImpl impl)) {
            problema = "";
            return;
        }
        Thread t = new Thread(() -> {
            try {
                impl.testConnection();
                problema = "";
                log.info("Correo listo: conexión con {} correcta.", impl.getHost());
            } catch (Exception e) {
                problema = "No se pudo conectar con el servidor de correo (" + impl.getHost()
                        + "). Revisa el usuario y la clave de aplicación de spring.mail.* .";
                log.error("CORREO: falló la conexión con {}: {}", impl.getHost(), e.getMessage());
            }
        }, "prueba-correo");
        t.setDaemon(true);
        t.start();
    }

    public String url(String ruta) {
        return urlPublica + ruta;
    }

    public static String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }

    /**
     * @param cuerpoHtml  contenido HTML (los datos variables ya deben venir escapados con esc())
     * @param boton       texto del botón (o null) que lleva a enlaceBoton
     */
    public void enviar(String para, String asunto, String textoPlano, String cuerpoHtml,
                       String boton, String enlaceBoton) {
        if (para == null || para.isBlank()) {
            return;
        }
        if (!configurado()) {
            log.warn("Correo no configurado (spring.mail.*). No se envió \"{}\".", asunto);
            return;
        }
        String html = """
                <div style="font-family:Segoe UI,Arial,sans-serif;max-width:540px;margin:auto;color:#1d2b25">
                  <div style="background:#003817;color:#fff;padding:18px 22px;border-radius:12px 12px 0 0">
                    <b style="font-size:18px;letter-spacing:.5px">HEALTH <span style="color:#5CCDA7">BIOMEDIC</span></b>
                    <div style="font-size:11px;color:#98FFE0;letter-spacing:1px">CALIDAD DE SERVICIO, CALIDAD DE VIDA</div>
                  </div>
                  <div style="border:1px solid #d5e3dc;border-top:0;padding:22px;border-radius:0 0 12px 12px;line-height:1.5">
                    %s
                    %s
                    <p style="font-size:12px;color:#6b7c74;margin-top:24px;border-top:1px solid #e3eee9;padding-top:12px">
                      HEALTHBIOMEDIC S.A.S. · Bogotá D.C. · %s<br>Este es un mensaje automático; por favor no lo respondas.</p>
                  </div>
                </div>
                """.formatted(cuerpoHtml,
                boton == null ? "" : """
                    <p style="text-align:center;margin:26px 0"><a href="%s" style="background:#009D71;color:#fff;
                    text-decoration:none;padding:12px 26px;border-radius:10px;font-weight:700">%s</a></p>"""
                        .formatted(esc(enlaceBoton), esc(boton)),
                esc(telefono));
        JavaMailSender mail = correo.getIfAvailable();
        CompletableFuture.runAsync(() -> {
            try {
                MimeMessage m = mail.createMimeMessage();
                MimeMessageHelper h = new MimeMessageHelper(m, true, "UTF-8");
                h.setFrom(remitente, "Health Biomedic");
                h.setTo(para);
                h.setSubject(asunto);
                h.setText(textoPlano + (enlaceBoton == null ? "" : "\n\n" + enlaceBoton), html);
                mail.send(m);
            } catch (Exception e) {
                problema = "El último correo no se pudo enviar. Revisa el usuario y la clave de spring.mail.* .";
                log.error("No se pudo enviar \"{}\": {}", asunto, e.toString());
            }
        });
    }
}
