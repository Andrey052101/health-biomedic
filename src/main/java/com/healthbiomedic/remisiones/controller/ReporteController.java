package com.healthbiomedic.remisiones.controller;

import java.io.IOException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.healthbiomedic.remisiones.model.Factura;
import com.healthbiomedic.remisiones.service.AlquilerService;
import com.healthbiomedic.remisiones.service.HistorialService;
import com.healthbiomedic.remisiones.service.ReporteService;

import jakarta.servlet.http.HttpSession;

/** Tablero de indicadores, exportación a Excel, historial de cambios y estado de pago. Solo administradores. */
@Controller
public class ReporteController {

    private final ReporteService reportes;
    private final AlquilerService alquileres;
    private final HistorialService historial;

    private final com.healthbiomedic.remisiones.service.EstudioService estudios;
    private final com.healthbiomedic.remisiones.service.TableroService tableros;

    public ReporteController(ReporteService reportes, AlquilerService alquileres, HistorialService historial,
                             com.healthbiomedic.remisiones.service.EstudioService estudios,
                             com.healthbiomedic.remisiones.service.TableroService tableros) {
        this.estudios = estudios;
        this.tableros = tableros;
        this.reportes = reportes;
        this.alquileres = alquileres;
        this.historial = historial;
    }

    private static boolean admin(HttpSession s) {
        return "ADMIN".equals(s.getAttribute("rol"));
    }

    private static com.healthbiomedic.remisiones.config.Permisos permisos(HttpSession s) {
        return com.healthbiomedic.remisiones.config.Permisos.de(s);
    }

    private static YearMonth mes(String texto) {
        if (texto == null || texto.isBlank()) {
            return YearMonth.now();
        }
        try {
            YearMonth m = YearMonth.parse(texto.trim());
            return m.getYear() < 2000 || m.getYear() > 2100 ? YearMonth.now() : m;
        } catch (DateTimeParseException e) {
            return YearMonth.now();
        }
    }

    @GetMapping("/admin/tablero")
    public String tablero(@RequestParam(required = false) String mes, HttpSession session, Model model) {
        if (!(permisos(session).isTablero())) {
            return "redirect:/";
        }
        YearMonth m = mes(mes);
        model.addAttribute("t", tableros.tablero(m));
        model.addAttribute("mes", m.toString());
        model.addAttribute("mesNombre", ReporteService.nombreMes(m));
        model.addAttribute("mesAnterior", m.minusMonths(1).toString());
        model.addAttribute("mesSiguiente", m.plusMonths(1).toString());
        return "tablero";
    }

    /** Estudio de clientes y de la empresa: un mes o el año completo (mes vacío). */
    @GetMapping("/admin/estudio")
    public String estudio(@RequestParam(required = false) Integer anio, @RequestParam(required = false) String mes,
                          HttpSession session, Model model) {
        if (!(permisos(session).isTablero())) {
            return "redirect:/";
        }
        int hoyAnio = java.time.LocalDate.now().getYear();
        int a = (anio == null || anio < 2000 || anio > 2100) ? hoyAnio : anio;
        Integer m = null;
        if (mes != null && !mes.isBlank()) {
            try {
                int v = Integer.parseInt(mes.trim());
                m = (v >= 1 && v <= 12) ? v : null;
            } catch (NumberFormatException e) {
                m = null;
            }
        }
        model.addAttribute("e", estudios.estudio(a, m));
        model.addAttribute("anio", a);
        model.addAttribute("mesSel", m);
        java.util.List<Integer> anios = new java.util.ArrayList<>();
        for (int y = hoyAnio + 1; y >= hoyAnio - 5; y--) {
            anios.add(y);
        }
        model.addAttribute("anios", anios);
        model.addAttribute("meses", new String[]{"Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic"});
        model.addAttribute("mesesLargos", new String[]{"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio",
                "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"});
        return "estudio";
    }

    @GetMapping("/admin/exportar")
    public ResponseEntity<byte[]> exportar(@RequestParam(required = false) String mes, HttpSession session)
            throws IOException {
        if (!(permisos(session).isTablero())) {
            return ResponseEntity.status(403).build();
        }
        YearMonth m = mes(mes);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"HealthBiomedic_" + m + ".xlsx\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(reportes.excel(m));
    }

    @GetMapping("/admin/historial")
    public String historial(@RequestParam(required = false) Long alquiler, HttpSession session, Model model) {
        if (!(permisos(session).isHistorial())) {
            return "redirect:/";
        }
        model.addAttribute("cambios", alquiler == null ? historial.recientes(300) : historial.deAlquiler(alquiler));
        model.addAttribute("filtro", alquiler);
        return "historial";
    }

    @PostMapping("/admin/alquiler/{id}/pago")
    public String pago(@PathVariable Long id, @RequestParam boolean pagada, HttpSession session,
                       @RequestParam(required = false) String volver, RedirectAttributes ra) {
        if (!(permisos(session).isPagos())) {
            return "redirect:/";
        }
        try {
            Factura f = alquileres.marcarPago(id, pagada);
            historial.registrar((String) session.getAttribute("usuario"), "PAGO", id,
                    f.getNumeroCobro() + (pagada ? " marcada como PAGADA" : " marcada como PENDIENTE"));
            ra.addFlashAttribute("exito", "Cuenta de cobro " + f.getNumeroCobro()
                    + (pagada ? " marcada como pagada." : " marcada como pendiente."));
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        // Solo se vuelve a pantallas conocidas (nunca a una dirección recibida del formulario)
        return switch (volver == null ? "" : volver) {
            case "inicio" -> "redirect:/";
            case "tablero" -> "redirect:/admin/tablero";
            default -> "redirect:/alquileres";
        };
    }
}
