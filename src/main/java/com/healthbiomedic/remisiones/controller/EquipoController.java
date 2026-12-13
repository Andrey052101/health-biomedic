package com.healthbiomedic.remisiones.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.healthbiomedic.remisiones.model.Equipo;
import com.healthbiomedic.remisiones.service.AlquilerService;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

@Controller
public class EquipoController {

    private static final String VOLVER = "redirect:/admin/inventario";

    private final AlquilerService service;

    public EquipoController(AlquilerService service) {
        this.service = service;
    }

    private boolean esAdmin(HttpSession session) {
        return "ADMIN".equals(session.getAttribute("rol"));
    }

    @GetMapping("/admin/inventario")
    public String inventario(HttpSession session, Model model) {
        if (!esAdmin(session)) {
            return "redirect:/login";
        }
        model.addAttribute("equipos", service.listarEquipos());
        model.addAttribute("ocupados", service.equiposOcupadosHoy());
        return "inventario";
    }

    @PostMapping("/admin/equipos")
    public String guardar(@Valid @ModelAttribute Equipo equipo,
                          BindingResult errores,
                          HttpSession session,
                          RedirectAttributes ra) {

        if (!esAdmin(session)) {
            return "redirect:/login";
        }
        if (errores.hasErrors()) {
            ra.addFlashAttribute("error", errores.getAllErrors().get(0).getDefaultMessage());
            return VOLVER;
        }

        try {
            service.guardarEquipo(equipo);
            ra.addFlashAttribute("exito", "Equipo registrado: " + equipo.getNombre());
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return VOLVER;
    }

    @PostMapping("/admin/equipos/{id}/editar")
    public String editar(@PathVariable Long id,
                         @Valid @ModelAttribute Equipo equipo,
                         BindingResult errores,
                         HttpSession session,
                         RedirectAttributes ra) {

        if (!esAdmin(session)) {
            return "redirect:/login";
        }
        if (errores.hasErrors()) {
            ra.addFlashAttribute("error", errores.getAllErrors().get(0).getDefaultMessage());
            return VOLVER;
        }

        try {
            service.actualizarEquipo(id, equipo);
            ra.addFlashAttribute("exito", "Equipo actualizado: " + equipo.getNombre());
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return VOLVER;
    }

    /** Guarda la lista de piezas (cantidad y nombre) que lleva el equipo. */
    @PostMapping("/admin/equipos/{id}/piezas")
    public String piezas(@PathVariable Long id,
                         @org.springframework.web.bind.annotation.RequestParam(name = "cantidad", required = false) java.util.List<String> cantidades,
                         @org.springframework.web.bind.annotation.RequestParam(name = "pieza", required = false) java.util.List<String> nombres,
                         HttpSession session,
                         RedirectAttributes ra) {
        if (!esAdmin(session)) {
            return "redirect:/login";
        }
        try {
            Equipo e = service.guardarPiezas(id, cantidades, nombres);
            ra.addFlashAttribute("exito", "Piezas guardadas: " + e.getNombre() + " (" + e.getListaPiezas().size() + ")");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return VOLVER;
    }

    @PostMapping("/admin/equipos/{id}/eliminar")
    public String eliminar(@PathVariable Long id,
                           HttpSession session,
                           RedirectAttributes ra) {

        if (!esAdmin(session)) {
            return "redirect:/login";
        }

        try {
            service.eliminarEquipo(id);
            ra.addFlashAttribute("exito", "Equipo eliminado del inventario.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return VOLVER;
    }
}