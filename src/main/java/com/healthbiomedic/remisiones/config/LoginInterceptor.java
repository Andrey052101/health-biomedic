package com.healthbiomedic.remisiones.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.healthbiomedic.remisiones.controller.LoginController;
import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;

@Component
public class LoginInterceptor implements HandlerInterceptor {

    private final UsuarioRepository usuarios;

    public LoginInterceptor(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {

        // El navegador no debe guardar copias de las páginas internas:
        // así, después de cerrar sesión, el botón "atrás" no muestra nada.
        res.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
        res.setHeader("Pragma", "no-cache");
        res.setDateHeader("Expires", 0);
        // (Las cabeceras de seguridad las pone FiltroSeguridad para todas las peticiones.)

        HttpSession s = req.getSession(false);
        String ruta = req.getRequestURI().substring(req.getContextPath().length());

        // La cuenta se vuelve a leer en cada petición: si un administrador la desactiva
        // o le cambia el rol, el cambio aplica de inmediato.
        Long usuarioId = (s == null) ? null : (Long) s.getAttribute("usuarioId");
        Usuario u = (usuarioId == null) ? null : usuarios.findById(usuarioId).orElse(null);
        if (u == null || !u.isActivo()) {
            if (s != null) {
                s.invalidate();
            }
            s = null;
        } else {
            LoginController.iniciarSesion(s, u);
        }
        String rol = (s == null) ? null : (String) s.getAttribute("rol");

        if (rol == null) {
            if (ruta.startsWith("/api/")) {
                res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            } else {
                res.sendRedirect(req.getContextPath() + "/login");
            }
            return false;
        }

        // Rutas /admin/...: cada rol entra solo a lo suyo (ver Permisos)
        boolean rutaAdmin = ruta.equals("/admin") || ruta.startsWith("/admin/");
        Permisos permisos = Permisos.de(s);
        if (rutaAdmin && !permisos.puedeEntrar(ruta)) {
            res.sendRedirect(req.getContextPath() + permisos.inicio());
            return false;
        }

        return true;
    }
}