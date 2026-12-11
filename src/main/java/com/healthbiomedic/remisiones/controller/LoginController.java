package com.healthbiomedic.remisiones.controller;

import java.time.LocalDateTime;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@Controller
public class LoginController {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder encoder;

    public LoginController(UsuarioRepository usuarioRepository, PasswordEncoder encoder) {
        this.usuarioRepository = usuarioRepository;
        this.encoder = encoder;
    }

    @GetMapping("/login")
    public String mostrarLogin(HttpSession session) {
        Object rol = session.getAttribute("rol");
        if (rol != null) {
            return Usuario.ADMIN.equals(rol) ? "redirect:/" : "redirect:/mis-alquileres";
        }
        return "login";
    }

    @PostMapping("/login")
    public String iniciarSesion(@RequestParam String usuario,
                                @RequestParam String contrasena,
                                HttpServletRequest request,
                                HttpSession session,
                                RedirectAttributes mensajes) {

        Usuario user = usuarioRepository.findByUsername(usuario.trim());

        if (user == null || !claveValida(user, contrasena)) {
            mensajes.addFlashAttribute("error", "Credenciales incorrectas.");
            return "redirect:/login";
        }

        // La clave es correcta, pero la cuenta tiene que estar aprobada y activa
        if (user.isPendiente()) {
            mensajes.addFlashAttribute("error",
                    "Tu cuenta está pendiente de aprobación. Te avisaremos cuando un administrador la active.");
            return "redirect:/login";
        }
        if (!user.isActivo()) {
            mensajes.addFlashAttribute("error", "Tu cuenta está desactivada. Comunícate con Health Biomedic.");
            return "redirect:/login";
        }

        request.changeSessionId();
        iniciarSesion(session, user);

        return user.isAdministrador() ? "redirect:/" : "redirect:/mis-alquileres";
    }

    /** Guarda en la sesión los datos que usa el resto de la aplicación. */
    public static void iniciarSesion(HttpSession session, Usuario user) {
        session.setAttribute("usuarioId", user.getId());
        session.setAttribute("usuario", user.getNombreCompleto());
        session.setAttribute("rol", user.getRolSesion());     // ADMIN, DOCTOR o CLIENTE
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
                                   RedirectAttributes mensajes) {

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
        usuarioRepository.save(nuevo);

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
