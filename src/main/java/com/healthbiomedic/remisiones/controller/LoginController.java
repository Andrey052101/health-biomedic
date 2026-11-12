package com.healthbiomedic.remisiones.controller;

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
            return "ADMIN".equals(rol) ? "redirect:/" : "redirect:/mis-alquileres";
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

        request.changeSessionId();
        session.setAttribute("usuario", user.getNombreCompleto());
        session.setAttribute("rol", user.getRol());

        return "ADMIN".equals(user.getRol()) ? "redirect:/" : "redirect:/mis-alquileres";
    }

    @PostMapping("/registro")
    public String registrarUsuario(@RequestParam String nombreCompleto,
                                   @RequestParam String username,
                                   @RequestParam String password,
                                   RedirectAttributes mensajes) {

        String nombre = nombreCompleto.trim();
        String user = username.trim();

        if (nombre.isEmpty() || user.isEmpty() || password.isBlank()) {
            mensajes.addFlashAttribute("error", "Todos los campos son obligatorios.");
            return "redirect:/login";
        }

        if (password.length() < 6) {
            mensajes.addFlashAttribute("error", "La contraseña debe tener al menos 6 caracteres.");
            return "redirect:/login";
        }

        if (usuarioRepository.existsByUsername(user)) {
            mensajes.addFlashAttribute("error", "Ese nombre de usuario ya existe.");
            return "redirect:/login";
        }

        // El nombre completo identifica al doctor en sus alquileres, por eso no puede repetirse
        if (usuarioRepository.existsByNombreCompletoIgnoreCase(nombre)) {
            mensajes.addFlashAttribute("error", "Ya existe una cuenta con ese nombre completo.");
            return "redirect:/login";
        }

        Usuario nuevo = new Usuario();
        nuevo.setNombreCompleto(nombre);
        nuevo.setUsername(user);
        nuevo.setPassword(encoder.encode(password));
        nuevo.setRol("DOCTOR");
        usuarioRepository.save(nuevo);

        mensajes.addFlashAttribute("exito", "Cuenta creada. Ahora inicia sesión.");
        return "redirect:/login";
    }

    @PostMapping("/logout")
    public String cerrarSesion(HttpSession session) {
        session.invalidate();
        return "redirect:/login";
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