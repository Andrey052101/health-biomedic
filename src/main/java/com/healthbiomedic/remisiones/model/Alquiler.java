package com.healthbiomedic.remisiones.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
public class Alquiler {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private Equipo equipo;

    private String clienteNombre;
    private String clinicaHospital;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private Double costoTotal;
    private String estado;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Equipo getEquipo() { return equipo; }
    public void setEquipo(Equipo equipo) { this.equipo = equipo; }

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