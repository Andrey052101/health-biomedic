package com.healthbiomedic.remisiones.controller;

import java.time.LocalDateTime;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import org.springframework.ui.Model;

import com.healthbiomedic.remisiones.config.IntentosLogin;
import com.healthbiomedic.remisiones.service.GoogleAuthService;
import com.healthbiomedic.remisiones.service.NotificacionService;
import com.healthbiomedic.remisiones.service.GoogleAuthService.PerfilGoogle;
import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@Controller
public class LoginController {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder encoder;
    private final IntentosLogin intentos;
    private final GoogleAuthService google;
    private final NotificacionService avisos;

    /** Topes por IP: intentos de login y solicitudes de cuenta por hora. */
    private static final int MAX_LOGIN_IP = 30;
    private static final int MAX_REGISTRO_IP = 5;

    public LoginController(UsuarioRepository usuarioRepository, PasswordEncoder encoder,
                           IntentosLogin intentos, GoogleAuthService google, NotificacionService avisos) {
        this.usuarioRepository = usuarioRepository;
        this.encoder = encoder;
        this.intentos = intentos;
        this.google = google;
        this.avisos = avisos;
    }

    @GetMapping("/login")
    public String mostrarLogin(HttpSession session, HttpServletRequest request, Model model) {
        Object rol = session.getAttribute("rol");
        if (rol != null) {
            return "redirect:" + com.healthbiomedic.remisiones.config.Permisos.de(session).inicio();
        }
        if (request.getParameter("expirada") != null && !model.containsAttribute("error")) {
            model.addAttribute("error", "Tu sesión expiró por seguridad. Vuelve a ingresar.");
        }
        model.addAttribute("googleClientId", google.activo() ? google.getClientId() : null);
        return "login";
    }

    /** Política de tratamiento de datos personales (pública). */
    @GetMapping("/privacidad")
    public String privacidad() {
        return "privacidad";
    }

    @GetMapping("/terminos")
    public String terminos() {
        return "terminos";
    }

    /** Versión vigente de la política; si cambia de forma sustancial, se sube el número. */
    public static final String VERSION_POLITICA = "datos v1 + términos v1";

    @PostMapping("/login")
    public String iniciarSesion(@RequestParam String usuario,
                                @RequestParam String contrasena,
                                HttpServletRequest request,
                                HttpSession session,
                                RedirectAttributes mensajes) {

        if (!intentos.permitir("login", request.getRemoteAddr(), MAX_LOGIN_IP, Duration.ofHours(1))) {
            mensajes.addFlashAttribute("error", "Demasiados intentos desde este equipo. Intenta más tarde.");
            return "redirect:/login";
        }

        String ip = request.getRemoteAddr();   // IP real del visitante (ver server.tomcat.remoteip.*)
        long espera = intentos.minutosBloqueado(usuario, ip);
        if (espera > 0) {
            mensajes.addFlashAttribute("error", esperaTexto(espera));
            return "redirect:/login";
        }

        Usuario user = usuarioRepository.findByUsername(usuario.trim());

        if (user == null || !claveValida(user, contrasena)) {
            IntentosLogin.Fallo f = intentos.fallo(usuario, ip);
            if (f.primerBloqueo() && user != null) {
                avisos.intentosFallidos(user, ip);
            }
            mensajes.addFlashAttribute("error", f.quedan() == 0
                    ? esperaTexto(f.minutosBloqueo()) + " Si olvidaste tu contraseña, usa «¿Olvidaste tu contraseña?»."
                    : "Credenciales incorrectas." + (f.quedan() <= 2 ? " Te quedan " + f.quedan() + " intento(s)." : ""));
            return "redirect:/login";
        }
        intentos.exito(usuario, ip);

        // La clave es correcta, pero la cuenta tiene que estar aprobada y activa
        if (user.isPendiente()) {
            mensajes.addFlashAttribute("error",
                    "Tu cuenta está pendiente de aprobación. Podrás entrar cuando un administrador la active.");
            return "redirect:/login";
        }
        if (!user.isActivo()) {
            mensajes.addFlashAttribute("error", "Tu cuenta está desactivada. Comunícate con Health Biomedic.");
            return "redirect:/login";
        }

        request.changeSessionId();
        iniciarSesion(session, user);
        user.setUltimoAcceso(LocalDateTime.now());
        usuarioRepository.save(user);
        REGISTRO.info("Inicio de sesión: '{}' ({}) con usuario y clave desde {}", user.getUsername(), user.getRol(), request.getRemoteAddr());

        return "redirect:" + com.healthbiomedic.remisiones.config.Permisos.de(user).inicio();
    }

    /**
     * "Continuar con Google". El botón entrega un token firmado por Google que se verifica en el servidor.
     * - Si el correo ya tiene cuenta: entra (si está aprobada y activa) y queda vinculada a Google.
     * - Si no tiene cuenta: se crea una solicitud PENDIENTE, igual que el registro normal.
     */
    @PostMapping("/login/google")
    public String ingresarConGoogle(@RequestParam(required = false) String credential,
                                    @RequestParam(defaultValue = Usuario.CLIENTE) String tipo,
                                    HttpServletRequest request,
                                    HttpSession session,
                                    RedirectAttributes mensajes) {

        if (!intentos.permitir("login", request.getRemoteAddr(), MAX_LOGIN_IP, Duration.ofHours(1))) {
            mensajes.addFlashAttribute("error", "Demasiados intentos desde este equipo. Intenta más tarde.");
            return "redirect:/login";
        }

        PerfilGoogle perfil;
        try {
            perfil = google.verificar(credential);
        } catch (IllegalArgumentException e) {
            mensajes.addFlashAttribute("error", e.getMessage());
            return "redirect:/login";
        }

        Usuario user = usuarioRepository.findByGoogleId(perfil.id());
        if (user == null) {
            List<Usuario> porCorreo = usuarioRepository.findByEmailIgnoreCase(perfil.email());
            if (porCorreo.size() > 1) {
                mensajes.addFlashAttribute("error",
                        "Hay varias cuentas con ese correo. Comunícate con Health Biomedic para unificarlas.");
                return "redirect:/login";
            }
            if (porCorreo.size() == 1) {
                user = porCorreo.get(0);
                user.setGoogleId(perfil.id());
                usuarioRepository.save(user);
            }
        }

        if (user == null) {
            if (!intentos.permitir("registro", request.getRemoteAddr(), MAX_REGISTRO_IP, Duration.ofHours(1))) {
                mensajes.addFlashAttribute("error", "Se enviaron demasiadas solicitudes desde este equipo. Intenta más tarde.");
                return "redirect:/login";
            }
            Usuario nuevo = new Usuario();
            nuevo.setNombreCompleto(nombreLibre(perfil.nombre(), perfil.email()));
            nuevo.setUsername(usuarioLibre(perfil.email()));
            nuevo.setPassword(encoder.encode(claveAleatoria()));   // entra con Google; puede crear clave desde su perfil
            nuevo.setRol(Usuario.DOCTOR.equals(tipo) ? Usuario.DOCTOR : Usuario.CLIENTE);
            nuevo.setEstado(Usuario.PENDIENTE);
            nuevo.setEmail(perfil.email());
            nuevo.setGoogleId(perfil.id());
            nuevo.setFechaRegistro(LocalDateTime.now());
            nuevo.setDatosAutorizadosEn(LocalDateTime.now());
            nuevo.setDatosAutorizacion(VERSION_POLITICA + " · aviso junto al botón de Google · IP " + request.getRemoteAddr());
            usuarioRepository.save(nuevo);
            avisos.nuevaSolicitud(nuevo);
            mensajes.addFlashAttribute("exito", "Solicitud enviada con tu cuenta de Google ("
                    + perfil.email() + "). Podrás entrar cuando un administrador la apruebe.");
            return "redirect:/login";
        }

        if (user.isPendiente()) {
            mensajes.addFlashAttribute("error",
                    "Tu cuenta está pendiente de aprobación. Podrás entrar cuando un administrador la active.");
            return "redirect:/login";
        }
        if (!user.isActivo()) {
            mensajes.addFlashAttribute("error", "Tu cuenta está desactivada. Comunícate con Health Biomedic.");
            return "redirect:/login";
        }

        request.changeSessionId();
        iniciarSesion(session, user);
        user.setUltimoAcceso(LocalDateTime.now());
        usuarioRepository.save(user);
        REGISTRO.info("Inicio de sesión: '{}' ({}) con Google desde {}", user.getUsername(), user.getRol(), request.getRemoteAddr());
        return "redirect:" + com.healthbiomedic.remisiones.config.Permisos.de(user).inicio();
    }

    private static String esperaTexto(long minutos) {
        return "Demasiados intentos fallidos desde este equipo. Intenta de nuevo en "
                + minutos + (minutos == 1 ? " minuto." : " minutos.");
    }

    private String usuarioLibre(String email) {
        String base = email.substring(0, email.indexOf('@')).replaceAll("[^A-Za-z0-9._-]", "");
        if (base.isEmpty()) {
            base = "usuario";
        }
        base = base.length() > 34 ? base.substring(0, 34) : base;
        String u = base;
        for (int i = 2; usuarioRepository.existsByUsername(u); i++) {
            u = base + i;
        }
        return u;
    }

    private String nombreLibre(String nombre, String email) {
        String n = limpiar(nombre, 120);
        if (n == null) {
            n = email;
        }
        return usuarioRepository.existsByNombreCompletoIgnoreCase(n) ? limpiar(n + " (" + email + ")", 120) : n;
    }

    private static String claveAleatoria() {
        byte[] b = new byte[24];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** Registro de inicios de sesión en app.log (usuario, rol e IP), para poder revisar accesos. */
    private static final org.slf4j.Logger REGISTRO = org.slf4j.LoggerFactory.getLogger("accesos");

    /** Guarda en la sesión los datos que usa el resto de la aplicación. */
    public static void iniciarSesion(HttpSession session, Usuario user) {
        session.setAttribute("usuarioId", user.getId());
        session.setAttribute("usuario", user.getNombreCompleto());
        session.setAttribute("rol", user.getRolSesion());     // ADMIN, LOGISTICA, CONTABILIDAD, DOCTOR o CLIENTE
        session.setAttribute("rolReal", user.getRol());       // incluye SUPERADMIN
        session.setAttribute("rolNombre", user.getRolNombre());
    }

    /**
     * Solicitud de cuenta: queda PENDIENTE hasta que un administrador la apruebe.
     * Quien se registra solo puede pedir ser Doctor o Cliente; nunca administrador.
     */
    @PostMapping("/registro")
    public String registrarUsuario(@RequestParam String nombreCompleto,
                                   @RequestParam String username,
                                   @RequestParam String password,
                                   @RequestParam(defaultValue = Usuario.DOCTOR) String tipo,
                                   @RequestParam(required = false) String documento,
                                   @RequestParam(required = false) String email,
                                   @RequestParam(required = false) String telefono,
                                   @RequestParam(required = false) String sitioWeb,
                                   @RequestParam(defaultValue = "false") boolean aceptaDatos,
                                   HttpServletRequest request,
                                   RedirectAttributes mensajes) {

        // Campo trampa: las personas no lo ven; los robots que llenan todo, sí lo llenan
        if (sitioWeb != null && !sitioWeb.isBlank()) {
            mensajes.addFlashAttribute("exito",
                    "Solicitud enviada. Podrás entrar cuando un administrador apruebe tu cuenta.");
            return "redirect:/login";
        }
        if (!intentos.permitir("registro", request.getRemoteAddr(), MAX_REGISTRO_IP, Duration.ofHours(1))) {
            mensajes.addFlashAttribute("error", "Se enviaron demasiadas solicitudes desde este equipo. Intenta más tarde.");
            return "redirect:/login";
        }

        if (!aceptaDatos) {
            mensajes.addFlashAttribute("error",
                    "Para solicitar la cuenta debes aceptar los términos de uso y autorizar el tratamiento de tus datos personales.");
            return "redirect:/login";
        }

        String nombre = nombreCompleto.trim();
        String user = username.trim();

        if (nombre.isEmpty() || user.isEmpty() || password.isBlank()) {
            mensajes.addFlashAttribute("error", "Nombre, usuario y contraseña son obligatorios.");
            return "redirect:/login";
        }
        if (nombre.length() > 120 || user.length() > 40) {
            mensajes.addFlashAttribute("error", "El nombre o el usuario son demasiado largos.");
            return "redirect:/login";
        }
        if (password.length() < 8) {
            mensajes.addFlashAttribute("error", "La contraseña debe tener al menos 8 caracteres.");
            return "redirect:/login";
        }
        if (usuarioRepository.existsByUsername(user)) {
            mensajes.addFlashAttribute("error", "Ese nombre de usuario ya existe.");
            return "redirect:/login";
        }
        // El nombre completo identifica a la persona o empresa en sus alquileres, por eso no puede repetirse
        if (usuarioRepository.existsByNombreCompletoIgnoreCase(nombre)) {
            mensajes.addFlashAttribute("error", "Ya existe una cuenta con ese nombre.");
            return "redirect:/login";
        }

        Usuario nuevo = new Usuario();
        nuevo.setNombreCompleto(nombre);
        nuevo.setUsername(user);
        nuevo.setPassword(encoder.encode(password));
        nuevo.setRol(Usuario.CLIENTE.equals(tipo) ? Usuario.CLIENTE : Usuario.DOCTOR);
        nuevo.setEstado(Usuario.PENDIENTE);
        nuevo.setDocumento(limpiar(documento, 30));
        nuevo.setEmail(limpiar(email, 120));
        nuevo.setTelefono(limpiar(telefono, 30));
        nuevo.setFechaRegistro(LocalDateTime.now());
        nuevo.setDatosAutorizadosEn(LocalDateTime.now());
        nuevo.setDatosAutorizacion(VERSION_POLITICA + " · casilla en el formulario de registro · IP " + request.getRemoteAddr());
        usuarioRepository.save(nuevo);
        avisos.nuevaSolicitud(nuevo);

        mensajes.addFlashAttribute("exito",
                "Solicitud enviada. Podrás entrar cuando un administrador apruebe tu cuenta.");
        return "redirect:/login";
    }

    @PostMapping("/logout")
    public String cerrarSesion(HttpSession session) {
        session.invalidate();
        return "redirect:/login";
    }

    static String limpiar(String valor, int max) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.trim();
        return v.length() > max ? v.substring(0, max) : v;
    }

    /**
     * Valida la clave contra el hash guardado. Si es una cuenta antigua con la clave sin cifrar,
     * la acepta una vez y la deja cifrada para siempre.
     */
    private boolean claveValida(Usuario user, String claveIngresada) {
        String guardada = user.getPassword();
        if (guardada == null) {
            return false;
        }
        if (guardada.startsWith("$2")) {
            return encoder.matches(claveIngresada, guardada);
        }
        if (guardada.equals(claveIngresada)) {
            user.setPassword(encoder.encode(claveIngresada));
            usuarioRepository.save(user);
            return true;
        }
        return false;
    }
}
