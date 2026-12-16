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

    /** Avisa a la empresa y a los super admin que la copia de seguridad de hoy falló. */
    public void copiaFallida(String motivo) {
        String html = """
                <p><b>La copia de seguridad automática de la base de datos falló.</b></p>
                <p style="font-size:13px;color:#52665d">Motivo: %s</p>
                <p>Mientras no se arregle, los datos nuevos no quedan respaldados. Revisa que MySQL esté
                encendido y que la carpeta de copias exista. La app volverá a intentarlo mañana a las 2:00 a. m.
                (o al reiniciarla).</p>
                """.formatted(esc(motivo));
        for (String para : destinosAdministracion()) {
            correo.enviar(para, "⚠ Falló la copia de seguridad · Health Biomedic",
                    "La copia de seguridad automática falló. Motivo: " + motivo, html, null, null);
        }
    }

    /** La app está encendida pero no se puede abrir desde internet (túnel, internet o dominio). */
    public void sinAccesoPublico(String direccion, String motivo, boolean recuperado) {
        String titulo = recuperado ? "✅ La app volvió a estar disponible · Health Biomedic"
                : "⚠ La app no se puede abrir desde internet · Health Biomedic";
        String html = recuperado
                ? "<p><b>La app ya se puede abrir de nuevo</b> en " + esc(direccion) + ".</p>"
                : """
                <p><b>La app está encendida, pero no se puede abrir desde internet</b> (%s).</p>
                <p style="font-size:13px;color:#52665d">Motivo: %s</p>
                <p>Revisa la conexión a internet del equipo o servidor y el túnel de Cloudflare.
                Te avisamos de nuevo cuando vuelva a funcionar.</p>
                """.formatted(esc(direccion), esc(motivo));
        for (String para : destinosAdministracion()) {
            correo.enviar(para, titulo, recuperado ? "La app volvió a estar disponible." : "La app no se puede abrir desde internet: " + motivo,
                    html, null, null);
        }
    }

    /** Correo de la empresa y de los super admin activos, sin repetir. */
    private Set<String> destinosAdministracion() {
        Set<String> destinos = new LinkedHashSet<>();
        if (!correoEmpresa.isBlank()) {
            destinos.add(correoEmpresa.trim().toLowerCase());
        }
        for (Usuario s : usuarios.findByRol(Usuario.SUPERADMIN)) {
            if (s.isActivo() && s.getEmail() != null && !s.getEmail().isBlank()) {
                destinos.add(s.getEmail().trim().toLowerCase());
            }
        }
        return destinos;
    }

    /** Última vez que se avisó a cada cuenta de intentos fallidos (máximo un aviso por hora). */
    private final java.util.Map<Long, java.time.Instant> ultimoAviso = new java.util.concurrent.ConcurrentHashMap<>();

    /** Como Facebook: avisa al dueño que alguien falló varias veces su contraseña. */
    public void intentosFallidos(Usuario u, String ip) {
        if (u.getEmail() == null || u.getEmail().isBlank()) {
            return;
        }
        java.time.Instant ahora = java.time.Instant.now();
        java.time.Instant antes = ultimoAviso.get(u.getId());
        if (antes != null && antes.plus(java.time.Duration.ofHours(1)).isAfter(ahora)) {
            return;
        }
        ultimoAviso.put(u.getId(), ahora);
        String html = """
                <p>Hola <b>%s</b>,</p>
                <p>Alguien escribió mal varias veces la contraseña de tu cuenta (usuario <b>%s</b>)
                desde la dirección <b>%s</b>. Por seguridad, ese equipo quedó en espera unos minutos.</p>
                <p><b>Si fuiste tú</b> y no recuerdas la contraseña, puedes crear una nueva con el botón.</p>
                <p><b>Si no fuiste tú</b>, tu cuenta sigue protegida y puedes seguir entrando normalmente.
                Te recomendamos usar una contraseña que no uses en otros sitios.</p>
                """.formatted(esc(u.getNombreCompleto()), esc(u.getUsername()), esc(ip));
        correo.enviar(u.getEmail(), "Intentos de ingreso a tu cuenta · Health Biomedic",
                "Hola " + u.getNombreCompleto() + ", alguien escribió mal varias veces la contraseña de tu cuenta desde "
                        + ip + ". Si fuiste tú y la olvidaste, créala de nuevo; si no, tu cuenta sigue protegida.",
                html, "Crear una contraseña nueva", correo.url("/recuperar"));
    }

    private static String nvl(String s) {
        return s == null || s.isBlank() ? "—" : s;
    }
}
