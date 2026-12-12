package com.healthbiomedic.remisiones.config;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.ui.Model;

import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Datos que necesitan todas las pantallas con sesión:
 *   cuenta            -> la persona que inició sesión (para el panel "Mi cuenta")
 *   solicitudesNuevas -> cuántas cuentas esperan aprobación (aviso para administradores)
 *   rutaActual        -> para volver a la misma pantalla después de guardar en el panel
 */
@ControllerAdvice
public class DatosComunes {

    private final UsuarioRepository usuarios;

    public DatosComunes(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    @ModelAttribute
    public void agregar(HttpServletRequest request, Model model) {
        HttpSession s = request.getSession(false);
        Long id = (s == null) ? null : (Long) s.getAttribute("usuarioId");
        if (id == null) {
            return;
        }
        Usuario yo = usuarios.findById(id).orElse(null);
        if (yo == null) {
            return;
        }
        model.addAttribute("cuenta", yo);
        model.addAttribute("rutaActual", request.getRequestURI().substring(request.getContextPath().length()));
        if (yo.isSuperAdmin()) {
            model.addAttribute("solicitudesNuevas", usuarios.findByRol(Usuario.DOCTOR).stream()
                    .filter(Usuario::isPendiente).count()
                    + usuarios.findByRol(Usuario.CLIENTE).stream().filter(Usuario::isPendiente).count());
        }
    }
}
