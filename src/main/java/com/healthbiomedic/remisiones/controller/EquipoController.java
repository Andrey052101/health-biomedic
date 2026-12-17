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

    private static final String VOLVER = "redirect:/admin/equipos";
    private static final String INVENTARIO = "redirect:/admin/inventario";

    /** Vuelve a la pantalla de donde vino el formulario (solo a una de las dos conocidas). */
    private static String volver(String desde) {
        return "inventario".equals(desde) ? INVENTARIO : VOLVER;
    }

    private final AlquilerService service;

    public EquipoController(AlquilerService service) {
        this.service = service;
    }

    private boolean esAdmin(HttpSession session) {
        return "ADMIN".equals(session.getAttribute("rol"));
    }

    private static com.healthbiomedic.remisiones.config.Permisos permisos(HttpSession s) {
        return com.healthbiomedic.remisiones.config.Permisos.de(s);
    }

    /** Inventario: lo que tiene la empresa, lo que costó y sus piezas. */
    @GetMapping("/admin/inventario")
    public String inventario(HttpSession session, Model model) {
        if (!(permisos(session).isInventario())) {
            return "redirect:/login";
        }
        java.util.List<Equipo> equipos = service.listarEquipos();
        model.addAttribute("equipos", equipos);
        model.addAttribute("ocupados", service.equiposOcupadosHoy());
        model.addAttribute("valorTotal", equipos.stream()
                .mapToDouble(e -> e.getValorCompra() == null ? 0 : e.getValorCompra()).sum());
        model.addAttribute("unidadesPiezas", equipos.stream().mapToInt(Equipo::getUnidadesPiezas).sum());
        model.addAttribute("verValor", permisos(session).isAdministrador());
        model.addAttribute("sinValor", equipos.stream()
                .filter(e -> e.getValorCompra() == null || e.getValorCompra() == 0).count());
        return "inventario";
    }

    /** Alquileres > Equipos y tarifas. */
    @GetMapping("/admin/equipos")
    public String equipos(HttpSession session, Model model) {
        if (!(permisos(session).isVerTarifas())) {
            return "redirect:/login";
        }
        model.addAttribute("equipos", service.listarEquipos());
        model.addAttribute("ocupados", service.equiposOcupadosHoy());
        return "equipos";
    }

    /** Editar los datos de inventario (incluye el valor de compra; no cambia la tarifa). */
    @PostMapping("/admin/equipos/{id}/inventario")
    public String editarInventario(@PathVariable Long id,
                                   @org.springframework.web.bind.annotation.RequestParam String nombre,
                                   @org.springframework.web.bind.annotation.RequestParam String codigoSerial,
                                   @org.springframework.web.bind.annotation.RequestParam String invima,
                                   @org.springframework.web.bind.annotation.RequestParam String categoria,
                                   @org.springframework.web.bind.annotation.RequestParam(required = false) String descripcion,
                                   @org.springframework.web.bind.annotation.RequestParam(required = false) Double valorCompra,
                                   HttpSession session, RedirectAttributes ra) {
        if (!(permisos(session).isInventario())) {
            return "redirect:/login";
        }
        try {
            if (!permisos(session).isAdministrador()) {
                valorCompra = service.buscarEquipo(id) == null ? null : service.buscarEquipo(id).getValorCompra();
            }
            Equipo e = service.actualizarInventario(id, nombre, codigoSerial, invima, categoria, descripcion, valorCompra);
            ra.addFlashAttribute("exito", "Inventario actualizado: " + e.getNombre());
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return INVENTARIO;
    }

    @PostMapping("/admin/equipos")
    public String guardar(@Valid @ModelAttribute Equipo equipo,
                          BindingResult errores,
                          @org.springframework.web.bind.annotation.RequestParam(required = false) String desde,
                          HttpSession session,
                          RedirectAttributes ra) {

        if (!(permisos(session).isAdministrador())) {
            return "redirect:/login";
        }
        if (errores.hasErrors()) {
            ra.addFlashAttribute("error", errores.getAllErrors().get(0).getDefaultMessage());
            return volver(desde);
        }

        try {
            service.guardarEquipo(equipo);
            ra.addFlashAttribute("exito", "Equipo registrado: " + equipo.getNombre());
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return volver(desde);
    }

    @PostMapping("/admin/equipos/{id}/editar")
    public String editar(@PathVariable Long id,
                         @Valid @ModelAttribute Equipo equipo,
                         BindingResult errores,
                         HttpSession session,
                         RedirectAttributes ra) {

        if (!(permisos(session).isTarifas())) {
            ra.addFlashAttribute("error", "Solo un super admin cambia las tarifas.");
            return volverSeguro(session);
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
        if (!(permisos(session).isInventario())) {
            return "redirect:/login";
        }
        try {
            Equipo e = service.guardarPiezas(id, cantidades, nombres);
            ra.addFlashAttribute("exito", "Piezas guardadas: " + e.getNombre() + " (" + e.getListaPiezas().size() + ")");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return INVENTARIO;
    }

    @PostMapping("/admin/equipos/{id}/eliminar")
    public String eliminar(@PathVariable Long id,
                           @org.springframework.web.bind.annotation.RequestParam(required = false) String desde,
                           HttpSession session,
                           RedirectAttributes ra) {

        if (!(permisos(session).isBorrarDefinitivo())) {
            ra.addFlashAttribute("error", "Solo un super admin elimina equipos.");
            return volverSeguro(session);
        }

        try {
            service.eliminarEquipo(id);
            ra.addFlashAttribute("exito", "Equipo eliminado.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return volver(desde);
    }

    private static String volverSeguro(HttpSession s) {
        return com.healthbiomedic.remisiones.config.Permisos.de(s).isVerTarifas() ? VOLVER : INVENTARIO;
    }
}
