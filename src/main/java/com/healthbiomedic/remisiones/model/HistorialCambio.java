package com.healthbiomedic.remisiones.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** Registro de quién creó, editó, borró o cambió el pago de un alquiler, y cuándo. No se edita ni se borra. */
@Entity
@Table(name = "historial_cambios", indexes = @Index(columnList = "alquilerId"))
public class HistorialCambio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDateTime fecha = LocalDateTime.now();

    @Column(length = 120)
    private String usuario;

    /** CREAR, EDITAR, ELIMINAR o PAGO. */
    @Column(length = 12)
    private String accion;

    private Long alquilerId;

    @Column(length = 2000)
    private String detalle;

    public HistorialCambio() {
    }

    public HistorialCambio(String usuario, String accion, Long alquilerId, String detalle) {
        this.usuario = usuario;
        this.accion = accion;
        this.alquilerId = alquilerId;
        this.detalle = detalle == null || detalle.length() <= 2000 ? detalle : detalle.substring(0, 1997) + "...";
    }

    public Long getId() { return id; }
    public LocalDateTime getFecha() { return fecha; }
    public String getUsuario() { return usuario; }
    public String getAccion() { return accion; }
    public Long getAlquilerId() { return alquilerId; }
    public String getDetalle() { return detalle; }

    public String getAccionNombre() {
        return switch (accion == null ? "" : accion) {
            case "CREAR" -> "Creó";
            case "EDITAR" -> "Editó";
            case "ELIMINAR" -> "Eliminó";
            case "PAGO" -> "Pago";
            default -> accion;
        };
    }
}
