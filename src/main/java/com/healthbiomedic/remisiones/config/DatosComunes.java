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
 *   clientesGuardados -> clientes de la sección "Clientes" (solo administradores)
 */
@ControllerAdvice
public class DatosComunes {

    private final UsuarioRepository usuarios;
    private final com.healthbiomedic.remisiones.repository.EmpresaRepository clientes;

    public DatosComunes(UsuarioRepository usuarios, com.healthbiomedic.remisiones.repository.EmpresaRepository clientes) {
        this.usuarios = usuarios;
        this.clientes = clientes;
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
        // Qué puede hacer esta persona (las pantallas muestran solo eso)
        model.addAttribute("p", Permisos.de(yo));
        model.addAttribute("rutaActual", request.getRequestURI().substring(request.getContextPath().length()));
        // Clientes guardados: para llenar el alquiler y escoger a nombre de quién salen los documentos
        if ("ADMIN".equals(s.getAttribute("rol"))) {
            model.addAttribute("clientesGuardados", clientes.findByOrderByNombreAsc());
        }
        if (yo.isAdministrador()) {
            model.addAttribute("solicitudesNuevas", usuarios.findAll().stream().filter(Usuario::isPendiente).count());
        }
    }
}
