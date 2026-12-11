package com.healthbiomedic.remisiones.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class LoginInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {

        // El navegador no debe guardar copias de las páginas internas:
        // así, después de cerrar sesión, el botón "atrás" no muestra nada.
        res.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
        res.setHeader("Pragma", "no-cache");
        res.setDateHeader("Expires", 0);

        // Cabeceras de seguridad básicas
        res.setHeader("X-Content-Type-Options", "nosniff");
        res.setHeader("X-Frame-Options", "DENY");
        res.setHeader("Referrer-Policy", "same-origin");

        HttpSession s = req.getSession(false);
        String rol = (s == null) ? null : (String) s.getAttribute("rol");
        String ruta = req.getRequestURI().substring(req.getContextPath().length());

        if (rol == null) {
            if (ruta.startsWith("/api/")) {
                res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            } else {
                res.sendRedirect(req.getContextPath() + "/login");
            }
            return false;
        }

        boolean rutaAdmin = ruta.equals("/admin") || ruta.startsWith("/admin/");
        if (rutaAdmin && !"ADMIN".equals(rol)) {
            res.sendRedirect(req.getContextPath() + "/mis-alquileres");
            return false;
        }

        return true;
    }
}