package com.healthbiomedic.remisiones.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.Set;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.support.RequestDataValueProcessor;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Protecciones que aplican a TODAS las peticiones:
 *
 * 1. Token anti-CSRF: cada formulario con th:action lleva un campo oculto "_csrf" con un valor
 *    aleatorio guardado en la sesión. Un POST sin ese valor (por ejemplo, desde otra página web
 *    que intente enviar formularios a nombre del usuario) se rechaza.
 * 2. Cabeceras de seguridad: impiden incrustar la app en otras páginas (clickjacking), que el
 *    navegador "adivine" tipos de archivo, y limitan de dónde se pueden cargar scripts.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class FiltroSeguridad extends OncePerRequestFilter {

    public static final String CAMPO = "_csrf";
    private static final String ATRIBUTO = "HB_CSRF";
    private static final String SIN_TOKEN = "HB_CSRF_FORM_GET";
    private static final Set<String> METODOS_SEGUROS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final String CSP = String.join("; ",
            "default-src 'self'",
            // Sin 'unsafe-inline': solo se ejecutan scripts de archivos (los de /js y los de estos sitios),
            // así un texto malicioso guardado en la base nunca podría ejecutarse como código.
            // static.cloudflareinsights.com: contador de visitas de Cloudflare (Web Analytics)
            "script-src 'self' https://cdn.jsdelivr.net https://accounts.google.com/gsi/client https://static.cloudflareinsights.com",
            "style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net https://fonts.googleapis.com https://accounts.google.com/gsi/style",
            "font-src 'self' data: https://fonts.gstatic.com https://cdn.jsdelivr.net",
            "img-src 'self' data: https://*.googleusercontent.com",
            "connect-src 'self' https://accounts.google.com/gsi/ https://cloudflareinsights.com",
            "frame-src https://accounts.google.com/gsi/",
            "frame-ancestors 'none'",
            "form-action 'self'",
            "base-uri 'self'",
            "object-src 'none'");

    /** Devuelve (y crea si hace falta) el token anti-CSRF de la sesión. */
    public static String token(HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        String t = (String) session.getAttribute(ATRIBUTO);
        if (t == null) {
            byte[] b = new byte[32];
            RANDOM.nextBytes(b);
            t = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
            session.setAttribute(ATRIBUTO, t);
        }
        return t;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        response.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=()");
        response.setHeader("Content-Security-Policy", CSP);
        if (request.isSecure()) {
            response.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
        }

        if (!METODOS_SEGUROS.contains(request.getMethod()) && !tokenValido(request)) {
            HttpSession session = request.getSession(false);
            if (session == null || session.getAttribute(ATRIBUTO) == null) {
                // Lo normal: la sesión expiró mientras el formulario estaba abierto
                response.sendRedirect(request.getContextPath() + "/login?expirada");
            } else {
                response.sendError(HttpServletResponse.SC_FORBIDDEN, "Solicitud no válida");
            }
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean tokenValido(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return false;
        }
        String esperado = (String) session.getAttribute(ATRIBUTO);
        String recibido = request.getParameter(CAMPO);
        if (recibido == null) {
            recibido = request.getHeader("X-CSRF-TOKEN");
        }
        return esperado != null && recibido != null
                && MessageDigest.isEqual(esperado.getBytes(StandardCharsets.UTF_8),
                                         recibido.getBytes(StandardCharsets.UTF_8));
    }

    /** Thymeleaf usa este bean para agregar el campo oculto "_csrf" a cada formulario con th:action. */
    @Configuration
    static class Config {
        @Bean(name = "requestDataValueProcessor")
        RequestDataValueProcessor requestDataValueProcessor() {
            return new RequestDataValueProcessor() {
                @Override
                public String processAction(HttpServletRequest request, String action, String httpMethod) {
                    // Los formularios GET (buscar, elegir mes) no llevan el token: si no, quedaría en la dirección
                    if (httpMethod != null && "GET".equalsIgnoreCase(httpMethod)) {
                        request.setAttribute(SIN_TOKEN, Boolean.TRUE);
                    }
                    return action;
                }

                @Override
                public String processFormFieldValue(HttpServletRequest request, String name, String value, String type) {
                    return value;
                }

                @Override
                public Map<String, String> getExtraHiddenFields(HttpServletRequest request) {
                    if (Boolean.TRUE.equals(request.getAttribute(SIN_TOKEN))) {
                        request.removeAttribute(SIN_TOKEN);
                        return Map.of();
                    }
                    return Map.of(CAMPO, token(request));
                }

                @Override
                public String processUrl(HttpServletRequest request, String url) {
                    return url;
                }
            };
        }
    }
}
