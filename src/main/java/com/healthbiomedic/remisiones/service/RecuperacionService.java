package com.healthbiomedic.remisiones.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.healthbiomedic.remisiones.config.IntentosLogin;
import com.healthbiomedic.remisiones.model.TokenRecuperacion;
import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.TokenRecuperacionRepository;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;


/**
 * "¿Olvidaste tu contraseña?":
 * 1. La persona escribe su usuario o correo.
 * 2. Si la cuenta existe, está activa y tiene correo, se le envía un enlace de UN solo uso que vence en 30 minutos.
 * 3. Con el enlace elige una contraseña nueva; los demás enlaces pendientes quedan anulados.
 * La respuesta en pantalla es siempre la misma, exista o no la cuenta, para no revelar quién está registrado.
 */
@Service
public class RecuperacionService {

    public static final int MINUTOS_VIGENCIA = 30;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UsuarioRepository usuarios;
    private final TokenRecuperacionRepository tokens;
    private final PasswordEncoder encoder;
    private final IntentosLogin intentos;
    private final CorreoService correo;

    public RecuperacionService(UsuarioRepository usuarios, TokenRecuperacionRepository tokens,
                               PasswordEncoder encoder, IntentosLogin intentos,
                               CorreoService correo) {
        this.usuarios = usuarios;
        this.tokens = tokens;
        this.encoder = encoder;
        this.intentos = intentos;
        this.correo = correo;
    }

    /** Busca la cuenta y, si corresponde, envía el enlace. No dice si encontró o no la cuenta. */
    @Transactional
    public void solicitar(String usuarioOCorreo) {
        if (usuarioOCorreo == null || usuarioOCorreo.isBlank() || usuarioOCorreo.length() > 120) {
            return;
        }
        String dato = usuarioOCorreo.trim();
        Usuario u = usuarios.findByUsername(dato);
        if (u == null) {
            List<Usuario> porCorreo = usuarios.findByEmailIgnoreCase(dato);
            u = porCorreo.size() == 1 ? porCorreo.get(0) : null;
        }
        if (u == null || !u.isActivo() || u.getEmail() == null || u.getEmail().isBlank()) {
            return;
        }

        anularPendientes(u.getId());
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(b);

        TokenRecuperacion t = new TokenRecuperacion();
        t.setUsuarioId(u.getId());
        t.setTokenHash(hash(token));
        t.setExpira(LocalDateTime.now().plusMinutes(MINUTOS_VIGENCIA));
        tokens.save(t);

        String enlace = correo.url("/recuperar/" + token);
        String para = u.getEmail();
        String nombre = u.getNombreCompleto();
        String usuario = u.getUsername();
        // CorreoService lo envía en segundo plano: la respuesta tarda lo mismo exista o no la cuenta
        enviar(para, nombre, usuario, enlace);
    }

    /** Devuelve el token si el enlace sigue siendo válido; null si no existe, venció o ya se usó. */
    public TokenRecuperacion validar(String token) {
        if (token == null || token.length() < 20 || token.length() > 100) {
            return null;
        }
        TokenRecuperacion t = tokens.findByTokenHash(hash(token));
        return t != null && t.isVigente() ? t : null;
    }

    @Transactional
    public void cambiarClave(String token, String nueva, String confirmar) {
        TokenRecuperacion t = validar(token);
        if (t == null) {
            throw new IllegalStateException("El enlace no es válido o ya venció. Solicita uno nuevo.");
        }
        if (nueva == null || nueva.length() < 8) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 8 caracteres.");
        }
        if (nueva.length() > 72) {
            throw new IllegalArgumentException("La contraseña es demasiado larga (máximo 72 caracteres).");
        }
        if (!nueva.equals(confirmar)) {
            throw new IllegalArgumentException("Las contraseñas no coinciden.");
        }
        Usuario u = usuarios.findById(t.getUsuarioId())
                .orElseThrow(() -> new IllegalStateException("La cuenta ya no existe."));
        u.setPassword(encoder.encode(nueva));
        usuarios.save(u);
        anularPendientes(u.getId());
        intentos.desbloquearCuenta(u.getUsername());   // si estaba bloqueada por intentos fallidos, se desbloquea
    }

    private void anularPendientes(Long usuarioId) {
        for (TokenRecuperacion viejo : tokens.findByUsuarioIdAndUsadoFalse(usuarioId)) {
            viejo.setUsado(true);
            tokens.save(viejo);
        }
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void enviar(String para, String nombre, String usuario, String enlace) {
        correo.enviar(para, "Restablece tu contraseña · Health Biomedic",
                "Hola " + nombre + ", recibimos una solicitud para restablecer la contraseña de tu cuenta (usuario: "
                        + usuario + "). El enlace sirve una sola vez y vence en " + MINUTOS_VIGENCIA
                        + " minutos. Si no fuiste tú, ignora este correo.",
                "<p>Hola <b>" + CorreoService.esc(nombre) + "</b>,</p>"
                        + "<p>Recibimos una solicitud para restablecer la contraseña de tu cuenta (usuario: <b>"
                        + CorreoService.esc(usuario) + "</b>).</p>"
                        + "<p style=\"font-size:13px;color:#52665d\">El enlace sirve una sola vez y vence en "
                        + MINUTOS_VIGENCIA + " minutos. Si no fuiste tú, ignora este correo: tu contraseña no cambia.</p>",
                "Elegir nueva contraseña", enlace);
    }
}
