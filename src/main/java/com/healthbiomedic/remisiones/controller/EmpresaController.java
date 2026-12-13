package com.healthbiomedic.remisiones.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.healthbiomedic.remisiones.model.Empresa;
import com.healthbiomedic.remisiones.service.EmpresaService;
import com.healthbiomedic.remisiones.service.HistorialService;

import jakarta.servlet.http.HttpSession;

/** Sección "Clientes": datos guardados de cada cliente y, si es tercerizado, su logo. Solo administradores. */
@Controller
public class EmpresaController {

    private static final String VOLVER = "redirect:/admin/clientes";

    private final EmpresaService empresas;
    private final HistorialService historial;

    public EmpresaController(EmpresaService empresas, HistorialService historial) {
        this.empresas = empresas;
        this.historial = historial;
    }

    private static boolean admin(HttpSession s) {
        return "ADMIN".equals(s.getAttribute("rol"));
    }

    @GetMapping("/admin/clientes")
    public String lista(HttpSession session, Model model) {
        if (!admin(session)) {
            return "redirect:/";
        }
        model.addAttribute("clientes", empresas.listar());
        return "clientes";
    }

    @PostMapping("/admin/clientes")
    public String crear(@RequestParam String nombre, @RequestParam(required = false) String nit,
                        @RequestParam(required = false) String direccion, @RequestParam(required = false) String ciudad,
                        @RequestParam(required = false) String telefono, @RequestParam(required = false) String email,
                        @RequestParam(required = false) String clinica,
                        @RequestParam(required = false) MultipartFile logo,
                        HttpSession session, RedirectAttributes ra) {
        return guardar(null, nombre, nit, direccion, ciudad, telefono, email, clinica, logo, false, session, ra);
    }

    @PostMapping("/admin/clientes/{id}/editar")
    public String editar(@PathVariable Long id, @RequestParam String nombre, @RequestParam(required = false) String nit,
                         @RequestParam(required = false) String direccion, @RequestParam(required = false) String ciudad,
                         @RequestParam(required = false) String telefono, @RequestParam(required = false) String email,
                         @RequestParam(required = false) String clinica,
                         @RequestParam(required = false) MultipartFile logo,
                         @RequestParam(defaultValue = "false") boolean quitarLogo,
                         HttpSession session, RedirectAttributes ra) {
        return guardar(id, nombre, nit, direccion, ciudad, telefono, email, clinica, logo, quitarLogo, session, ra);
    }

    private String guardar(Long id, String nombre, String nit, String direccion, String ciudad, String telefono,
                           String email, String clinica, MultipartFile logo, boolean quitarLogo, HttpSession session, RedirectAttributes ra) {
        if (!admin(session)) {
            return "redirect:/";
        }
        try {
            Empresa e = empresas.guardar(id, nombre, nit, direccion, ciudad, telefono, email, clinica, logo, quitarLogo);
            historial.registrar((String) session.getAttribute("usuario"), id == null ? "CLI_CREAR" : "CLI_EDITAR",
                    null, "Cliente: " + e.getNombre());
            ra.addFlashAttribute("exito", "Cliente guardado: " + e.getNombre());
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (java.io.IOException e) {
            ra.addFlashAttribute("error", "No se pudo leer el logo. Intenta con otra imagen.");
        }
        return VOLVER;
    }

    @PostMapping("/admin/clientes/{id}/eliminar")
    public String eliminar(@PathVariable Long id, HttpSession session, RedirectAttributes ra) {
        if (!admin(session)) {
            return "redirect:/";
        }
        Empresa e = empresas.buscar(id);
        if (e != null) {
            empresas.eliminar(id);
            historial.registrar((String) session.getAttribute("usuario"), "CLI_ELIMINAR", null,
                    "Cliente: " + e.getNombre());
            ra.addFlashAttribute("exito", "Cliente eliminado: " + e.getNombre());
        }
        return VOLVER;
    }

    /** Logo para ver en pantalla (solo administradores). */
    @GetMapping("/admin/clientes/{id}/logo")
    public ResponseEntity<byte[]> logo(@PathVariable Long id, HttpSession session) {
        if (!admin(session)) {
            return ResponseEntity.status(403).build();
        }
        Empresa e = empresas.buscar(id);
        if (e == null || e.getLogo() == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(e.getLogoTipo()))
                .cacheControl(CacheControl.noCache().cachePrivate())
                .body(e.getLogo());
    }
}
