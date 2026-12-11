package com.healthbiomedic.remisiones.controller;

import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.service.UsuarioService;

import jakarta.servlet.http.HttpSession;

/** Sección "Usuarios" (solo administradores) y "Mi cuenta" (cualquier persona con sesión). */
@Controller
public class UsuarioController {

    private static final String VOLVER = "redirect:/admin/usuarios";

    private final UsuarioService service;

    public UsuarioController(UsuarioService service) {
        this.service = service;
    }

    private Usuario yo(HttpSession session) {
        return service.buscar((Long) session.getAttribute("usuarioId"));
    }

    /** Ejecuta una acción y deja el mensaje de éxito o de error para la siguiente pantalla. */
    private String hacer(RedirectAttributes ra, String volver, String exito, Runnable accion) {
        try {
            accion.run();
            ra.addFlashAttribute("exito", exito);
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return volver;
    }

    // ---------------------------------------------------------------- sección Usuarios

    @GetMapping("/admin/usuarios")
    public String usuarios(HttpSession session, Model model) {
        Usuario yo = yo(session);
        if (yo == null || !yo.isAdministrador()) {
            return "redirect:/login";
        }
        List<Usuario> lista = service.listar();
        model.addAttribute("usuarios", lista);
        model.addAttribute("yo", yo);
        model.addAttribute("svc", service);
        model.addAttribute("pendientes", lista.stream().filter(Usuario::isPendiente).count());
        model.addAttribute("activos", lista.stream().filter(Usuario::isActivo).count());
        model.addAttribute("doctores", lista.stream().filter(u -> Usuario.DOCTOR.equals(u.getRol())).count());
        model.addAttribute("clientes", lista.stream().filter(u -> Usuario.CLIENTE.equals(u.getRol())).count());
        return "usuarios";
    }

    @PostMapping("/admin/usuarios")
    public String crear(@RequestParam String nombreCompleto, @RequestParam String username,
                        @RequestParam String password, @RequestParam String rol,
                        @RequestParam(required = false) String documento,
                        @RequestParam(required = false) String email,
                        @RequestParam(required = false) String telefono,
                        HttpSession session, RedirectAttributes ra) {
        return hacer(ra, VOLVER, "Usuario creado: " + nombreCompleto.trim(),
                () -> service.crear(yo(session), nombreCompleto, username, password, rol, documento, email, telefono));
    }

    @PostMapping("/admin/usuarios/{id}/aprobar")
    public String aprobar(@PathVariable Long id, @RequestParam(required = false) String rol,
                          HttpSession session, RedirectAttributes ra) {
        return hacer(ra, VOLVER, "Cuenta aprobada. Ya puede iniciar sesión.",
                () -> service.aprobar(yo(session), id, rol));
    }

    @PostMapping("/admin/usuarios/{id}/rechazar")
    public String rechazar(@PathVariable Long id, HttpSession session, RedirectAttributes ra) {
        return hacer(ra, VOLVER, "Solicitud rechazada y eliminada.",
                () -> service.rechazar(yo(session), id));
    }

    @PostMapping("/admin/usuarios/{id}/rol")
    public String rol(@PathVariable Long id, @RequestParam String rol, HttpSession session, RedirectAttributes ra) {
        return hacer(ra, VOLVER, "Rol actualizado.", () -> service.cambiarRol(yo(session), id, rol));
    }

    @PostMapping("/admin/usuarios/{id}/estado")
    public String estado(@PathVariable Long id, @RequestParam boolean activo,
                         HttpSession session, RedirectAttributes ra) {
        return hacer(ra, VOLVER, activo ? "Cuenta activada." : "Cuenta desactivada. Ya no puede entrar.",
                () -> service.cambiarEstado(yo(session), id, activo));
    }

    @PostMapping("/admin/usuarios/{id}/clave")
    public String clave(@PathVariable Long id, @RequestParam String clave,
                        HttpSession session, RedirectAttributes ra) {
        return hacer(ra, VOLVER, "Contraseña restablecida. Entrégasela a la persona por un medio seguro.",
                () -> service.restablecerClave(yo(session), id, clave));
    }

    @PostMapping("/admin/usuarios/{id}/editar")
    public String editar(@PathVariable Long id, @RequestParam String nombreCompleto,
                         @RequestParam(required = false) String documento,
                         @RequestParam(required = false) String email,
                         @RequestParam(required = false) String telefono,
                         HttpSession session, RedirectAttributes ra) {
        return hacer(ra, VOLVER, "Datos actualizados.",
                () -> service.editarDatos(yo(session), id, nombreCompleto, documento, email, telefono));
    }

    // ---------------------------------------------------------------- Mi cuenta (panel lateral)

    @PostMapping("/cuenta/perfil")
    public String perfil(@RequestParam String nombreCompleto,
                         @RequestParam(required = false) String documento,
                         @RequestParam(required = false) String email,
                         @RequestParam(required = false) String telefono,
                         @RequestParam(defaultValue = "/") String volver,
                         HttpSession session, RedirectAttributes ra) {
        return hacer(ra, "redirect:" + rutaSegura(volver), "Tus datos se guardaron.", () -> {
            Usuario u = service.editarPerfil(yo(session), nombreCompleto, documento, email, telefono);
            LoginController.iniciarSesion(session, u);
        });
    }

    @PostMapping("/cuenta/clave")
    public String miClave(@RequestParam String actual, @RequestParam String nueva, @RequestParam String confirmar,
                          @RequestParam(defaultValue = "/") String volver,
                          HttpSession session, RedirectAttributes ra) {
        return hacer(ra, "redirect:" + rutaSegura(volver), "Tu contraseña se cambió.",
                () -> service.cambiarMiClave(yo(session), actual, nueva, confirmar));
    }

    /** Solo se vuelve a rutas internas de la app (evita redirecciones a otros sitios). */
    private static String rutaSegura(String ruta) {
        if (ruta == null || !ruta.startsWith("/") || ruta.startsWith("//") || ruta.contains("\\")) {
            return "/";
        }
        return ruta;
    }
}
