package com.healthbiomedic.remisiones.controller;

import java.time.Duration;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.healthbiomedic.remisiones.config.IntentosLogin;
import com.healthbiomedic.remisiones.service.RecuperacionService;

import jakarta.servlet.http.HttpServletRequest;

/** Pantallas de "¿Olvidaste tu contraseña?" (públicas, sin sesión). */
@Controller
public class RecuperacionController {

    private static final String AVISO = "Si los datos corresponden a una cuenta activa con correo registrado, "
            + "te enviamos un enlace para restablecer la contraseña. Revisa tu bandeja de entrada y la carpeta de spam.";

    private final RecuperacionService service;
    private final IntentosLogin intentos;

    public RecuperacionController(RecuperacionService service, IntentosLogin intentos) {
        this.service = service;
        this.intentos = intentos;
    }

    @GetMapping("/recuperar")
    public String formulario(Model model) {
        model.addAttribute("paso", "pedir");
        return "recuperar";
    }

    @PostMapping("/recuperar")
    public String pedir(@RequestParam(required = false) String dato, HttpServletRequest request, RedirectAttributes ra) {
        if (!intentos.permitir("recuperar", request.getRemoteAddr(), 5, Duration.ofHours(1))) {
            ra.addFlashAttribute("error", "Se hicieron demasiadas solicitudes desde este equipo. Intenta más tarde.");
            return "redirect:/recuperar";
        }
        service.solicitar(dato);
        ra.addFlashAttribute("exito", AVISO);
        return "redirect:/login";
    }

    @GetMapping("/recuperar/{token}")
    public String nuevaClave(@PathVariable String token, Model model, RedirectAttributes ra) {
        if (service.validar(token) == null) {
            ra.addFlashAttribute("error", "El enlace no es válido, ya se usó o venció. Solicita uno nuevo.");
            return "redirect:/recuperar";
        }
        model.addAttribute("paso", "nueva");
        model.addAttribute("token", token);
        return "recuperar";
    }

    @PostMapping("/recuperar/{token}")
    public String guardar(@PathVariable String token,
                          @RequestParam String nueva,
                          @RequestParam String confirmar,
                          RedirectAttributes ra) {
        try {
            service.cambiarClave(token, nueva, confirmar);
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/recuperar/" + token;
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/recuperar";
        }
        ra.addFlashAttribute("exito", "Listo, tu contraseña se cambió. Ya puedes ingresar con la nueva.");
        return "redirect:/login";
    }
}
