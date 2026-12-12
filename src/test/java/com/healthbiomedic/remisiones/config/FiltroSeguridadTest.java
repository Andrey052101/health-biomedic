package com.healthbiomedic.remisiones.config;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;


/** Flujo crítico 1: protección anti-CSRF de todos los formularios POST. */
class FiltroSeguridadTest {

    private final FiltroSeguridad filtro = new FiltroSeguridad();

    @Test
    void postSinSesionRedirigeALogin() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/alquilar");
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filtro.doFilter(req, res, chain);
        assertEquals("/login?expirada", res.getRedirectedUrl());
        assertNull(chain.getRequest(), "no debe llegar al controlador");
    }

    @Test
    void postConTokenFalsoDa403() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/alquilar");
        FiltroSeguridad.token(req);
        req.addParameter("_csrf", "falso");
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filtro.doFilter(req, res, chain);
        assertEquals(403, res.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void postConTokenValidoPasaYPoneCabeceras() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/alquilar");
        req.addParameter("_csrf", FiltroSeguridad.token(req));
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filtro.doFilter(req, res, chain);
        assertNotNull(chain.getRequest());
        assertEquals("DENY", res.getHeader("X-Frame-Options"));
        String csp = res.getHeader("Content-Security-Policy");
        String scripts = csp.substring(csp.indexOf("script-src"), csp.indexOf(';', csp.indexOf("script-src")));
        assertFalse(scripts.contains("unsafe-inline"), "no se permiten scripts dentro de las páginas");
    }
}
