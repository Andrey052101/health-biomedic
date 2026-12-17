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
import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;
import com.healthbiomedic.remisiones.service.AlquilerService;
import com.healthbiomedic.remisiones.service.HistorialService;

import jakarta.servlet.http.HttpSession;

@Controller
public class AlquilerController {

    private static final String MSG_PASADO = "Las fechas no pueden estar en el pasado.";

    private final AlquilerService service;
    private final UsuarioRepository usuarios;
    private final HistorialService historial;

    public AlquilerController(AlquilerService service, UsuarioRepository usuarios, HistorialService historial) {
        this.service = service;
        this.usuarios = usuarios;
        this.historial = historial;
    }

    /** Nombres de los doctores activos, para sugerirlos al llenar el campo "Doctor". */
    private List<String> nombresDoctores() {
        return usuarios.findByRol(Usuario.DOCTOR).stream()
                .filter(Usuario::isActivo)
                .map(Usuario::getNombreCompleto)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    @GetMapping("/")
    public String panelAdmin(HttpSession session, Model model) {
        if (!"ADMIN".equals(session.getAttribute("rol"))) {
            return "redirect:" + com.healthbiomedic.remisiones.config.Permisos.de(session).inicio();
        }

        List<Alquiler> lista = service.listarAlquileresActivos();

        model.addAttribute("equipos", service.listarEquipos());
        model.addAttribute("alquileres", lista);
        model.addAttribute("ocupados", service.equiposOcupadosHoy());
        model.addAttribute("facturado", service.totalCobrado());
        model.addAttribute("enCurso", lista.stream().filter(a -> "EN_CURSO".equals(a.getFase())).count());
        model.addAttribute("proximos", lista.stream().filter(a -> "PROXIMO".equals(a.getFase())).count());
        model.addAttribute("hoy", LocalDate.now());
        model.addAttribute("doctores", nombresDoctores());
        model.addAttribute("puedeSolicitar", true);
        model.addAttribute("pagos", service.facturasPorAlquiler());
        model.addAttribute("volver", "inicio");
        return "admin";
    }

    @GetMapping("/mis-alquileres")
    public String panelDoctor(HttpSession session, Model model) {
        if (com.healthbiomedic.remisiones.config.Permisos.de(session).isVerTodos()) {
            return "redirect:" + com.healthbiomedic.remisiones.config.Permisos.de(session).inicio();
        }

        String rol = (String) session.getAttribute("rol");
        List<Alquiler> mis = service.listarAlquileresDe((Long) session.getAttribute("usuarioId"), rol);

        model.addAttribute("equipos", service.listarEquipos());
        model.addAttribute("misAlquileres", mis);
        model.addAttribute("pagos", service.facturasDe(mis));
        model.addAttribute("doctores", nombresDoctores());
        model.addAttribute("puedeSolicitar", service.puedeSolicitar(rol));
        model.addAttribute("enCurso", mis.stream().filter(a -> "EN_CURSO".equals(a.getFase())).count());
        model.addAttribute("proximos", mis.stream().filter(a -> "PROXIMO".equals(a.getFase())).count());
        model.addAttribute("hoy", LocalDate.now());
        return "cliente";
    }

    /** Pestaña "Alquileres": todos los alquileres (el doctor solo ve los suyos). */
    @GetMapping("/alquileres")
    public String alquileres(HttpSession session, Model model) {
        boolean admin = "ADMIN".equals(session.getAttribute("rol"));
        String rol = (String) session.getAttribute("rol");
        // Administración, logística y contabilidad ven todos; clientes y doctores, solo los suyos
        List<Alquiler> lista = com.healthbiomedic.remisiones.config.Permisos.de(session).isVerTodos() ? service.listarAlquileres()
                : service.listarAlquileresDe((Long) session.getAttribute("usuarioId"), rol);

        model.addAttribute("alquileres",
                lista.stream().sorted(Comparator.comparing(Alquiler::getId).reversed()).toList());
        model.addAttribute("equipos", service.listarEquipos());
        model.addAttribute("hoy", LocalDate.now());
        model.addAttribute("admin", admin);
        model.addAttribute("pagos", com.healthbiomedic.remisiones.config.Permisos.de(session).isVerTodos() ? service.facturasPorAlquiler() : service.facturasDe(lista));
        model.addAttribute("doctores", nombresDoctores());
        model.addAttribute("puedeSolicitar", service.puedeSolicitar(rol));
        return "alquileres";
    }

    @PostMapping("/alquilar")
    public String alquilar(@RequestParam(required = false) List<Long> equipoIds,
                           @RequestParam String clienteNombre,
                           @RequestParam String clinicaHospital,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin,
                           @RequestParam(required = false) String doctorNombre,
                           @RequestParam(required = false) String paciente,
                           @RequestParam(required = false) String cedulaPaciente,
                           @RequestParam(required = false) String eps,
                           HttpSession session,
                           RedirectAttributes ra) {

        String rol = (String) session.getAttribute("rol");
        boolean admin = "ADMIN".equals(rol);
        String usuario = (String) session.getAttribute("usuario");
        String volver = admin ? "redirect:/" : "redirect:/mis-alquileres";

        if (!service.puedeSolicitar(rol)) {
            ra.addFlashAttribute("error", "Tu cuenta es de consulta: no puede solicitar alquileres.");
            return volver;
        }

        // Un cliente siempre alquila a nombre de su empresa (la vinculada, o su nombre), sin importar el formulario
        String empresa = admin ? null : service.empresaDe((Long) session.getAttribute("usuarioId"));
        String cliente = admin ? clienteNombre.trim() : (empresa != null ? empresa : usuario);

        if (!admin && fechaInicio.isBefore(LocalDate.now())) {
            ra.addFlashAttribute("error", MSG_PASADO);
            return volver;
        }

        try {
            Alquiler alquiler = service.guardarAlquiler(
                    equipoIds, cliente, clinicaHospital.trim(), fechaInicio, fechaFin,
                    doctorNombre, paciente, cedulaPaciente,
                    admin ? null : (Long) session.getAttribute("usuarioId"));
            alquiler = service.ponerEps(alquiler.getId(), eps);
            historial.registrar(usuario, alquiler.isSolicitado() ? "SOLICITAR" : "CREAR", alquiler.getId(),
                    historial.describir(historial.foto(alquiler)));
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
                         @RequestParam(required = false) String doctorNombre,
                         @RequestParam(required = false) String paciente,
                         @RequestParam(required = false) String cedulaPaciente,
                         @RequestParam(required = false) String eps,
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
            java.util.Map<String, String> antes = historial.foto(service.buscarAlquiler(id));
            Alquiler editado = service.actualizarAlquiler(id, equipoIds,
                    clienteNombre == null ? null : clienteNombre.trim(),
                    clinicaHospital.trim(), fechaInicio, fechaFin,
                    doctorNombre, paciente, cedulaPaciente, rol, usuario);
            editado = service.ponerEps(id, eps);
            historial.registrar(usuario, "EDITAR", id, historial.diferencias(antes, historial.foto(editado)));
            ra.addFlashAttribute("exito",
                    "Alquiler #" + id + " actualizado. La remisión y la cuenta de cobro se recalcularon.");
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
        String volver = "ADMIN".equals(rol) ? "redirect:/alquileres" : "redirect:/mis-alquileres";
        if (!com.healthbiomedic.remisiones.config.Permisos.de(session).isBorrarDefinitivo()) {
            ra.addFlashAttribute("error", "Solo un super admin puede borrar definitivamente. Usa «Cancelar» con el motivo.");
            return volver;
        }

        try {
            String datos = historial.describir(historial.foto(service.buscarAlquiler(id)));
            service.eliminarAlquiler(id, rol, usuario);
            historial.registrar(usuario, "ELIMINAR", id, datos);
            ra.addFlashAttribute("exito",
                    "Alquiler #" + id + " borrado definitivamente junto con su remisión y su cuenta de cobro.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return volver;
    }

    /** Cancela sin borrar (con motivo). Oficina: cualquiera no devuelto. Cliente: sus solicitudes por confirmar. */
    @PostMapping("/alquiler/{id}/cancelar")
    public String cancelar(@PathVariable Long id, @RequestParam(required = false) String motivo,
                           HttpSession session, RedirectAttributes ra) {
        com.healthbiomedic.remisiones.config.Permisos p = com.healthbiomedic.remisiones.config.Permisos.de(session);
        String usuario = (String) session.getAttribute("usuario");
        String volver = p.isVerTodos() ? "redirect:/alquileres" : "redirect:/mis-alquileres";
        if (!p.isCancelar() && !p.isCliente()) {
            ra.addFlashAttribute("error", "Tu cuenta no puede cancelar alquileres.");
            return volver;
        }
        try {
            Alquiler a = service.cancelar(id, motivo, p.isCancelar(), (Long) session.getAttribute("usuarioId"));
            historial.registrar(usuario, "CANCELAR", id, "Cliente: " + a.getClienteNombre() + " · Motivo: " + a.getMotivoCancelacion());
            ra.addFlashAttribute("exito", "Alquiler #" + id + " cancelado. Queda guardado en el historial.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return volver;
    }

    /** La oficina confirma una solicitud de un cliente. */
    @PostMapping("/alquiler/{id}/confirmar")
    public String confirmar(@PathVariable Long id, HttpSession session, RedirectAttributes ra) {
        if (!com.healthbiomedic.remisiones.config.Permisos.de(session).isConfirmar()) {
            ra.addFlashAttribute("error", "Solo la oficina confirma solicitudes.");
            return "redirect:/mis-alquileres";
        }
        try {
            Alquiler a = service.confirmar(id);
            historial.registrar((String) session.getAttribute("usuario"), "CONFIRMAR", id, "Cliente: " + a.getClienteNombre());
            ra.addFlashAttribute("exito", "Solicitud #" + id + " confirmada.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/alquileres";
    }

    /** Logística: marcar entregado o devuelto (o deshacer una entrega). */
    @PostMapping("/admin/alquiler/{id}/logistica")
    public String logistica(@PathVariable Long id, @RequestParam String estado, HttpSession session, RedirectAttributes ra) {
        if (!com.healthbiomedic.remisiones.config.Permisos.de(session).isMoverLogistica()) {
            return "redirect:/mis-alquileres";
        }
        try {
            Alquiler a = service.moverLogistica(id, estado);
            String accion = Alquiler.ENTREGADO.equals(estado) ? "ENTREGAR" : Alquiler.DEVUELTO.equals(estado) ? "DEVOLVER" : "DESHACER";
            historial.registrar((String) session.getAttribute("usuario"), accion, id, "Cliente: " + a.getClienteNombre());
            ra.addFlashAttribute("exito", "Alquiler #" + id + ": " + a.getEstadoNombre().toLowerCase() + ".");
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/alquileres";
    }

    @GetMapping("/alquiler/{id}/confirmacion")
    public String confirmacion(@PathVariable Long id, HttpSession session, Model model) {
        String rol = (String) session.getAttribute("rol");

        Alquiler alquiler = service.buscarAlquiler(id);
        if (!service.puedeVer(alquiler, rol, (Long) session.getAttribute("usuarioId"))) {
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