package com.healthbiomedic.remisiones.service;

import static com.healthbiomedic.remisiones.service.CorreoService.esc;

import java.util.LinkedHashSet;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;

/**
 * Correos automáticos sobre las cuentas:
 * - A los super admin (y al correo de la empresa) cuando llega una solicitud de cuenta nueva.
 * - A la persona cuando su cuenta es aprobada.
 */
@Service
public class NotificacionService {

    private final CorreoService correo;
    private final UsuarioRepository usuarios;
    private final String correoEmpresa;

    public NotificacionService(CorreoService correo, UsuarioRepository usuarios,
                               @Value("${empresa.email:}") String correoEmpresa) {
        this.correo = correo;
        this.usuarios = usuarios;
        this.correoEmpresa = correoEmpresa;
    }

    public void nuevaSolicitud(Usuario u) {
        Set<String> destinos = new LinkedHashSet<>();
        if (!correoEmpresa.isBlank()) {
            destinos.add(correoEmpresa.trim().toLowerCase());
        }
        for (Usuario s : usuarios.findByRol(Usuario.SUPERADMIN)) {
            if (s.isActivo() && s.getEmail() != null && !s.getEmail().isBlank()) {
                destinos.add(s.getEmail().trim().toLowerCase());
            }
        }
        String tipo = Usuario.CLIENTE.equals(u.getRol()) ? "Empresa cliente" : "Doctor";
        String html = """
                <p>Llegó una <b>nueva solicitud de cuenta</b> en la plataforma:</p>
                <table style="border-collapse:collapse;font-size:14px">
                  <tr><td style="padding:4px 14px 4px 0;color:#52665d">Nombre</td><td><b>%s</b></td></tr>
                  <tr><td style="padding:4px 14px 4px 0;color:#52665d">Tipo</td><td>%s</td></tr>
                  <tr><td style="padding:4px 14px 4px 0;color:#52665d">Cédula / NIT</td><td>%s</td></tr>
                  <tr><td style="padding:4px 14px 4px 0;color:#52665d">Correo</td><td>%s</td></tr>
                  <tr><td style="padding:4px 14px 4px 0;color:#52665d">Teléfono</td><td>%s</td></tr>
                </table>
                <p>Verifica que la persona o empresa sea real antes de aprobarla.</p>
                """.formatted(esc(u.getNombreCompleto()), tipo, esc(nvl(u.getDocumento())),
                esc(nvl(u.getEmail())), esc(nvl(u.getTelefono())));
        String texto = "Nueva solicitud de cuenta: " + u.getNombreCompleto() + " (" + tipo + "). "
                + "Revísala en la sección Usuarios.";
        for (String para : destinos) {
            correo.enviar(para, "Nueva solicitud de cuenta: " + u.getNombreCompleto(), texto, html,
                    "Revisar solicitudes", correo.url("/admin/usuarios"));
        }
    }

    public void cuentaAprobada(Long usuarioId) {
        usuarios.findById(usuarioId).ifPresent(u -> {
            if (u.getEmail() == null || u.getEmail().isBlank()) {
                return;
            }
            String html = """
                    <p>Hola <b>%s</b>,</p>
                    <p>¡Tu cuenta en la plataforma de Health Biomedic fue <b>aprobada</b>! Tu rol es <b>%s</b>.</p>
                    <p>Ingresa con tu usuario <b>%s</b>%s.</p>
                    """.formatted(esc(u.getNombreCompleto()), esc(u.getRolNombre()), esc(u.getUsername()),
                    u.getGoogleId() != null ? " o con el botón «Continuar con Google»" : " y la contraseña que elegiste");
            correo.enviar(u.getEmail(), "Tu cuenta fue aprobada · Health Biomedic",
                    "Hola " + u.getNombreCompleto() + ", tu cuenta fue aprobada con el rol " + u.getRolNombre()
                            + ". Ya puedes ingresar con tu usuario " + u.getUsername() + ".",
                    html, "Ingresar a la plataforma", correo.url("/login"));
        });
    }

    private static String nvl(String s) {
        return s == null || s.isBlank() ? "—" : s;
    }
}
