package com.healthbiomedic.remisiones.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.AlquilerItem;
import com.healthbiomedic.remisiones.model.Equipo;
import com.healthbiomedic.remisiones.service.AlquilerService;

import jakarta.servlet.http.HttpSession;

@Controller
public class CalendarioController {

    private final AlquilerService service;

    public CalendarioController(AlquilerService service) {
        this.service = service;
    }

    @GetMapping("/calendario")
    public String calendario(HttpSession session) {
        if (session.getAttribute("rol") == null) {
            return "redirect:/login";
        }
        return "calendario";
    }

    /**
     * Datos del calendario (una entrada por cada equipo de cada alquiler).
     * Cualquier usuario con sesión ve qué equipos están alquilados y entre qué fechas.
     * Los datos del cliente y los documentos solo se envían al administrador o al doctor dueño del alquiler.
     */
    @GetMapping("/api/alquileres")
    @ResponseBody
    public ResponseEntity<List<Map<String, Object>>> alquileres(HttpSession session) {
        String rol = (String) session.getAttribute("rol");
        Long usuarioId = (Long) session.getAttribute("usuarioId");

        if (rol == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        List<Map<String, Object>> salida = new ArrayList<>();

        for (Alquiler a : service.listarAlquileresActivos()) {
            for (AlquilerItem item : a.getItems()) {
                Equipo e = item.getEquipo();

                Map<String, Object> m = new LinkedHashMap<>();
                m.put("equipoId", e.getId());
                m.put("equipo", e.getNombre());
                m.put("categoria", e.getCategoria());
                m.put("serie", e.getCodigoSerial());
                m.put("invima", e.getInvima());
                m.put("descripcion", e.getDescripcion());
                m.put("inicio", a.getFechaInicio().toString());
                m.put("fin", a.getFechaFin().toString());

                if (service.puedeVer(a, rol, usuarioId)) {
                    m.put("id", a.getId());
                    m.put("cliente", a.getClienteNombre());
                    m.put("clinica", a.getClinicaHospital());
                }
                salida.add(m);
            }
        }

        return ResponseEntity.ok(salida);
    }
}