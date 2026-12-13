package com.healthbiomedic.remisiones.service;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.HistorialCambio;
import com.healthbiomedic.remisiones.repository.HistorialCambioRepository;

/** Historial de cambios de los alquileres: quién hizo qué y cuándo. */
@Service
public class HistorialService {

    private static final DateTimeFormatter F = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final HistorialCambioRepository repo;

    public HistorialService(HistorialCambioRepository repo) {
        this.repo = repo;
    }

    /** Foto de los datos de un alquiler para comparar antes y después de editarlo. */
    public Map<String, String> foto(Alquiler a) {
        Map<String, String> m = new LinkedHashMap<>();
        if (a == null) {
            return m;
        }
        m.put("Equipos", a.getNombresEquipos());
        m.put("Cliente", a.getClienteNombre());
        m.put("Clínica", a.getClinicaHospital());
        m.put("Doctor", a.getDoctorNombre());
        m.put("Paciente", a.getPaciente());
        m.put("Cédula paciente", a.getCedulaPaciente());
        m.put("EPS", a.getEps());
        m.put("Inicio", a.getFechaInicio() == null ? null : a.getFechaInicio().format(F));
        m.put("Fin", a.getFechaFin() == null ? null : a.getFechaFin().format(F));
        m.put("Subtotal", a.getCostoTotal() == null ? null : String.format("$ %,.0f", a.getCostoTotal()).replace(',', '.'));
        return m;
    }

    public String describir(Map<String, String> datos) {
        List<String> partes = new ArrayList<>();
        datos.forEach((k, v) -> {
            if (v != null && !v.isBlank()) {
                partes.add(k + ": " + v);
            }
        });
        return String.join(" · ", partes);
    }

    public String diferencias(Map<String, String> antes, Map<String, String> despues) {
        List<String> cambios = new ArrayList<>();
        despues.forEach((k, v) -> {
            String a = antes.get(k);
            if (!Objects.equals(vacio(a), vacio(v))) {
                cambios.add(k + ": " + (vacio(a) == null ? "—" : a) + " → " + (vacio(v) == null ? "—" : v));
            }
        });
        return cambios.isEmpty() ? "Sin cambios en los datos" : String.join(" · ", cambios);
    }

    private static String vacio(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    public void registrar(String usuario, String accion, Long alquilerId, String detalle) {
        repo.save(new HistorialCambio(usuario, accion, alquilerId, detalle));
    }

    public List<HistorialCambio> recientes(int max) {
        return repo.findAllByOrderByFechaDescIdDesc(PageRequest.of(0, max));
    }

    public List<HistorialCambio> deAlquiler(Long alquilerId) {
        return repo.findByAlquilerIdOrderByFechaDescIdDesc(alquilerId);
    }
}
