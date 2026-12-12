package com.healthbiomedic.remisiones.service;

import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import jakarta.mail.internet.MimeMessage;

/**
 * Envía los correos de la plataforma con el diseño de Health Biomedic.
 * Se envían en segundo plano para que la página no espere al servidor de correo.
 * Si spring.mail.* no está configurado, el correo no se envía y solo queda una nota en el registro.
 */
@Service
public class CorreoService {

    private static final Logger log = LoggerFactory.getLogger(CorreoService.class);

    private final ObjectProvider<JavaMailSender> correo;
    private final String remitente;
    private final String urlPublica;
    private final String telefono;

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
            log.warn("Correo no configurado (spring.mail.*). No se envió \"{}\" a {}. {}", asunto, para,
                    enlaceBoton == null ? "" : "Enlace: " + enlaceBoton);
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
                log.error("No se pudo enviar \"{}\" a {}: {}", asunto, para, e.toString());
            }
        });
    }
}
