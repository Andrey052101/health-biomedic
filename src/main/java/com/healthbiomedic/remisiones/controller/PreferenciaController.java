package com.healthbiomedic.remisiones.controller;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class PreferenciaController {

    @PostMapping("/preferencia")
    public String guardarPreferencia(@RequestParam String tema, HttpServletResponse response) {

        if (tema.matches("[A-Za-z-]{1,20}")) {
            Cookie cookie = new Cookie("tema", tema);
            cookie.setMaxAge(7 * 24 * 60 * 60);
            cookie.setPath("/");
            cookie.setHttpOnly(true);
            response.addCookie(cookie);
        }

        return "redirect:/";
    }
}