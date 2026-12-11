package com.healthbiomedic.remisiones.controller;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.Factura;
import com.healthbiomedic.remisiones.model.Remision;
import com.healthbiomedic.remisiones.service.AlquilerService;

import jakarta.servlet.http.HttpSession;

@Controller
public class AlquilerController {

    private static final String MSG_PASADO = "Las fechas no pueden estar en el pasado.";

    private final AlquilerService service;

    public AlquilerController(AlquilerService service) {
        this.service = service;
    }

    @GetMapping("/")
    public String panelAdmin(HttpSession session, Model model) {
        if (!"ADMIN".equals(session.getAttribute("rol"))) {
            return "redirect:/mis-alquileres";
        }

        List<Alquiler> lista = service.listarAlquileresActivos();

        model.addAttribute("equipos", service.listarEquipos());
        model.addAttribute("alquileres", lista);
        model.addAttribute("ocupados", service.equiposOcupadosHoy());
        model.addAttribute("facturado", service.totalFacturado());
        model.addAttribute("enCurso", lista.stream().filter(a -> "EN_CURSO".equals(a.getFase())).count());
        model.addAttribute("proximos", lista.stream().filter(a -> "PROXIMO".equals(a.getFase())).count());
        model.addAttribute("hoy", LocalDate.now());
        return "admin";
    }

    @GetMapping("/mis-alquileres")
    public String panelDoctor(HttpSession session, Model model) {
        if ("ADMIN".equals(session.getAttribute("rol"))) {
            return "redirect:/";
        }

        String usuario = (String) session.getAttribute("usuario");
        List<Alquiler> mis = service.listarAlquileresDe(usuario);

        model.addAttribute("equipos", service.listarEquipos());
        model.addAttribute("misAlquileres", mis);
        model.addAttribute("enCurso", mis.stream().filter(a -> "EN_CURSO".equals(a.getFase())).count());
        model.addAttribute("proximos", mis.stream().filter(a -> "PROXIMO".equals(a.getFase())).count());
        model.addAttribute("hoy", LocalDate.now());
        return "cliente";
    }

    /** Pestaña "Alquileres": todos los alquileres (el doctor solo ve los suyos). */
    @GetMapping("/alquileres")
    public String alquileres(HttpSession session, Model model) {
        boolean admin = "ADMIN".equals(session.getAttribute("rol"));
        String usuario = (String) session.getAttribute("usuario");

        List<Alquiler> lista = admin ? service.listarAlquileres() : service.listarAlquileresDe(usuario);

        model.addAttribute("alquileres",
                lista.stream().sorted(Comparator.comparing(Alquiler::getId).reversed()).toList());
        model.addAttribute("equipos", service.listarEquipos());
        model.addAttribute("hoy", LocalDate.now());
        model.addAttribute("admin", admin);
        return "alquileres";
    }

    @PostMapping("/alquilar")
    public String alquilar(@RequestParam(required = false) List<Long> equipoIds,
                           @RequestParam String clienteNombre,
                           @RequestParam String clinicaHospital,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin,
                           HttpSession session,
                           RedirectAttributes ra) {

        boolean admin = "ADMIN".equals(session.getAttribute("rol"));
        String usuario = (String) session.getAttribute("usuario");

        // Un doctor siempre alquila a su propio nombre, sin importar lo que llegue del formulario
        String cliente = admin ? clienteNombre.trim() : usuario;
        String volver = admin ? "redirect:/" : "redirect:/mis-alquileres";

        if (!admin && fechaInicio.isBefore(LocalDate.now())) {
            ra.addFlashAttribute("error", MSG_PASADO);
            return volver;
        }

        try {
            Alquiler alquiler = service.guardarAlquiler(
                    equipoIds, cliente, clinicaHospital.trim(), fechaInicio, fechaFin);
            // La remisión y la factura ya quedaron generadas; la persona decide si las descarga
            return "redirect:/alquiler/" + alquiler.getId() + "/confirmacion";
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return volver;
        }
    }

    @PostMapping("/alquiler/{id}/editar")
    public String editar(@PathVariable Long id,
                         @RequestParam(required = false) List<Long> equipoIds,
                         @RequestParam(required = false) String clienteNombre,
                         @RequestParam String clinicaHospital,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin,
                         HttpSession session,
                         RedirectAttributes ra) {

        String rol = (String) session.getAttribute("rol");
        String usuario = (String) session.getAttribute("usuario");
        boolean admin = "ADMIN".equals(rol);
        String volver = admin ? "redirect:/" : "redirect:/mis-alquileres";

        if (!admin && fechaInicio.isBefore(LocalDate.now())) {
            ra.addFlashAttribute("error", MSG_PASADO);
            return volver;
        }

        try {
            service.actualizarAlquiler(id, equipoIds,
                    clienteNombre == null ? null : clienteNombre.trim(),
                    clinicaHospital.trim(), fechaInicio, fechaFin, rol, usuario);
            ra.addFlashAttribute("exito",
                    "Alquiler #" + id + " actualizado. La remisión y la factura se recalcularon.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return volver;
    }

    @PostMapping("/alquiler/{id}/eliminar")
    public String eliminar(@PathVariable Long id,
                           HttpSession session,
                           RedirectAttributes ra) {

        String rol = (String) session.getAttribute("rol");
        String usuario = (String) session.getAttribute("usuario");
        String volver = "ADMIN".equals(rol) ? "redirect:/" : "redirect:/mis-alquileres";

        try {
            service.eliminarAlquiler(id, rol, usuario);
            ra.addFlashAttribute("exito",
                    "Alquiler #" + id + " eliminado junto con su remisión y su factura.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return volver;
    }

    @GetMapping("/alquiler/{id}/confirmacion")
    public String confirmacion(@PathVariable Long id, HttpSession session, Model model) {
        String rol = (String) session.getAttribute("rol");
        String usuario = (String) session.getAttribute("usuario");

        Alquiler alquiler = service.buscarAlquiler(id);
        if (!service.puedeVer(alquiler, rol, usuario)) {
            return "redirect:/";
        }

        Remision remision = service.buscarRemision(id);
        Factura factura = service.buscarFactura(id);
        if (remision == null || factura == null) {
            return "redirect:/";
        }

        model.addAttribute("alq", alquiler);
        model.addAttribute("remision", remision);
        model.addAttribute("factura", factura);
        return "confirmacion";
    }
}