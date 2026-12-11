package com.healthbiomedic.remisiones.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;

@Entity
public class Alquiler {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Equipos del alquiler (uno o varios). */
    @OneToMany(mappedBy = "alquiler", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("id ASC")
    private List<AlquilerItem> items = new ArrayList<>();

    private String clienteNombre;
    private String clinicaHospital;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private Double costoTotal;
    private String estado;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public List<AlquilerItem> getItems() { return items; }
    public void setItems(List<AlquilerItem> items) { this.items = items; }

    public String getClienteNombre() { return clienteNombre; }
    public void setClienteNombre(String clienteNombre) { this.clienteNombre = clienteNombre; }

    public String getClinicaHospital() { return clinicaHospital; }
    public void setClinicaHospital(String clinicaHospital) { this.clinicaHospital = clinicaHospital; }

    public LocalDate getFechaInicio() { return fechaInicio; }
    public void setFechaInicio(LocalDate fechaInicio) { this.fechaInicio = fechaInicio; }

    public LocalDate getFechaFin() { return fechaFin; }
    public void setFechaFin(LocalDate fechaFin) { this.fechaFin = fechaFin; }

    public Double getCostoTotal() { return costoTotal; }
    public void setCostoTotal(Double costoTotal) { this.costoTotal = costoTotal; }

    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }

    /** Agrega un equipo al alquiler con su tarifa por día. */
    public void agregarItem(Equipo equipo, double valorDia) {
        AlquilerItem item = new AlquilerItem();
        item.setAlquiler(this);
        item.setEquipo(equipo);
        item.setValorDia(valorDia);
        items.add(item);
    }

    /** Suma de las tarifas por día de todos los equipos. No se guarda en la base. */
    public double getValorDiaTotal() {
        return items.stream()
                .mapToDouble(i -> i.getValorDia() == null ? 0 : i.getValorDia())
                .sum();
    }

    /** Un nombre si hay un equipo; "N equipos" si hay varios. */
    public String getResumenEquipos() {
        if (items.isEmpty()) {
            return "Sin equipos";
        }
        if (items.size() == 1) {
            return items.get(0).getEquipo().getNombre();
        }
        return items.size() + " equipos";
    }

    /** Nombres separados por coma. */
    public String getNombresEquipos() {
        return items.stream().map(i -> i.getEquipo().getNombre()).collect(Collectors.joining(", "));
    }

    /** Ids separados por coma (para rellenar el formulario de edición). */
    public String getIdsEquipos() {
        return items.stream().map(i -> String.valueOf(i.getEquipo().getId())).collect(Collectors.joining(","));
    }

    /** Días de alquiler (cuenta el día de salida y el de devolución). No se guarda en la base. */
    public long getDias() {
        if (fechaInicio == null || fechaFin == null) {
            return 0;
        }
        return ChronoUnit.DAYS.between(fechaInicio, fechaFin) + 1;
    }

    /** Fase según la fecha de hoy: PROXIMO, EN_CURSO o FINALIZADO. No se guarda en la base. */
    public String getFase() {
        if (fechaInicio == null || fechaFin == null) {
            return "EN_CURSO";
        }
        LocalDate hoy = LocalDate.now();
        if (fechaFin.isBefore(hoy)) {
            return "FINALIZADO";
        }
        if (fechaInicio.isAfter(hoy)) {
            return "PROXIMO";
        }
        return "EN_CURSO";
    }
}