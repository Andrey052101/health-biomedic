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

    /** Quien solicita y paga: la empresa cliente (o el nombre registrado de quien lo creó). */
    private String clienteNombre;
    private String clinicaHospital;

    /** Médico que usa los equipos (puede ser un doctor registrado). Él ve el alquiler en modo lectura. */
    private String doctorNombre;
    private String paciente;
    private String cedulaPaciente;

    /** EPS del paciente (aparece en la remisión). */
    @jakarta.persistence.Column(length = 120)
    private String eps;

    /**
     * Cuenta dueña del alquiler (el cliente) y cuenta del médico asignado.
     * Los permisos se deciden por estos ids, nunca por el nombre: así nadie puede
     * ver alquileres ajenos cambiándose el nombre en su perfil.
     */
    private Long clienteId;
    private Long doctorId;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private Double costoTotal;
    /** SOLICITADO, ACTIVO (confirmado), ENTREGADO, DEVUELTO o CANCELADO. */
    private String estado;
    @jakarta.persistence.Column(length = 300)
    private String motivoCancelacion;
    private java.time.LocalDateTime entregadoEn;
    private java.time.LocalDateTime devueltoEn;

    /** Ya se envió el recordatorio de devolución (se reinicia si cambia la fecha de fin). */
    private Boolean recordatorioEnviado;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public List<AlquilerItem> getItems() { return items; }
    public void setItems(List<AlquilerItem> items) { this.items = items; }

    public String getClienteNombre() { return clienteNombre; }
    public void setClienteNombre(String clienteNombre) { this.clienteNombre = clienteNombre; }

    public Long getClienteId() { return clienteId; }
    public void setClienteId(Long clienteId) { this.clienteId = clienteId; }
    public Long getDoctorId() { return doctorId; }
    public void setDoctorId(Long doctorId) { this.doctorId = doctorId; }

    public String getDoctorNombre() { return doctorNombre; }
    public void setDoctorNombre(String doctorNombre) { this.doctorNombre = doctorNombre; }
    public String getPaciente() { return paciente; }
    public void setPaciente(String paciente) { this.paciente = paciente; }
    public String getCedulaPaciente() { return cedulaPaciente; }
    public void setCedulaPaciente(String cedulaPaciente) { this.cedulaPaciente = cedulaPaciente; }

    public String getEps() { return eps; }
    public void setEps(String eps) { this.eps = eps; }
    public String getClinicaHospital() { return clinicaHospital; }
    public void setClinicaHospital(String clinicaHospital) { this.clinicaHospital = clinicaHospital; }

    public LocalDate getFechaInicio() { return fechaInicio; }
    public void setFechaInicio(LocalDate fechaInicio) { this.fechaInicio = fechaInicio; }

    public LocalDate getFechaFin() { return fechaFin; }
    public void setFechaFin(LocalDate fechaFin) { this.fechaFin = fechaFin; }

    public Double getCostoTotal() { return costoTotal; }
    public void setCostoTotal(Double costoTotal) { this.costoTotal = costoTotal; }

    public boolean isRecordatorioEnviado() { return Boolean.TRUE.equals(recordatorioEnviado); }
    public void setRecordatorioEnviado(Boolean v) { this.recordatorioEnviado = v; }

    public static final String SOLICITADO = "SOLICITADO";
    public static final String CONFIRMADO = "ACTIVO";
    public static final String ENTREGADO = "ENTREGADO";
    public static final String DEVUELTO = "DEVUELTO";
    public static final String CANCELADO = "CANCELADO";
    /** Estados en los que el equipo queda apartado (no se puede alquilar a otro en esas fechas). */
    public static final java.util.List<String> OCUPAN = java.util.List.of(SOLICITADO, CONFIRMADO, ENTREGADO);

    public String getEstado() { return estado; }
    public boolean isCancelado() { return CANCELADO.equals(estado); }
    public boolean isSolicitado() { return SOLICITADO.equals(estado); }
    public boolean isOcupa() { return estado == null || OCUPAN.contains(estado); }
    public String getEstadoNombre() {
        if (estado == null) {
            return "Confirmado";
        }
        return switch (estado) {
            case SOLICITADO -> "Por confirmar";
            case ENTREGADO -> "Entregado";
            case DEVUELTO -> "Devuelto";
            case CANCELADO -> "Cancelado";
            default -> "Confirmado";
        };
    }
    public String getMotivoCancelacion() { return motivoCancelacion; }
    public void setMotivoCancelacion(String m) { this.motivoCancelacion = m; }
    public java.time.LocalDateTime getEntregadoEn() { return entregadoEn; }
    public void setEntregadoEn(java.time.LocalDateTime t) { this.entregadoEn = t; }
    public java.time.LocalDateTime getDevueltoEn() { return devueltoEn; }
    public void setDevueltoEn(java.time.LocalDateTime t) { this.devueltoEn = t; }
    public void setEstado(String estado) { this.estado = estado; }

    /** Agrega un equipo al alquiler con su tarifa por día. */
    public void agregarItem(Equipo equipo, double valorDia) {
        AlquilerItem item = new AlquilerItem();
        item.setAlquiler(this);
        item.setEquipo(equipo);
        item.setValorDia(valorDia);
        item.setPiezas(equipo.getPiezas());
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