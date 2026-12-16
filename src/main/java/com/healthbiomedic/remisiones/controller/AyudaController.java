package com.healthbiomedic.remisiones.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Manual de uso, preguntas frecuentes y soporte. Lo ve cualquier usuario que haya entrado. */
@Controller
public class AyudaController {

    private final String correo;
    private final String telefono;

    public AyudaController(@Value("${empresa.email:}") String correo, @Value("${empresa.telefono:}") String telefono) {
        this.correo = correo;
        this.telefono = telefono;
    }

    @GetMapping("/ayuda")
    public String ayuda(Model model) {
        model.addAttribute("correoSoporte", correo);
        model.addAttribute("telefonoSoporte", telefono);
        model.addAttribute("enlaceCorreo", "mailto:" + correo);
        model.addAttribute("enlaceTelefono", "tel:+57" + telefono.replaceAll("[^0-9]", ""));
        return "ayuda";
    }
}
