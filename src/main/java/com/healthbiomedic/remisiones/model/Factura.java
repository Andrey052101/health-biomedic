package com.healthbiomedic.remisiones.model;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
public class Factura {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private Alquiler alquiler;

    @Column(unique = true)
    private String numeroFactura;

    private LocalDate fecha = LocalDate.now();

    /** Días y valor por día congelados al momento de alquilar (si la tarifa cambia después, la factura no cambia). */
    private Long dias;
    private Double valorDia;

    private Double subtotal;
    private Double impuestos;
    private Double totalPagar;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Alquiler getAlquiler() { return alquiler; }
    public void setAlquiler(Alquiler alquiler) { this.alquiler = alquiler; }

    public String getNumeroFactura() { return numeroFactura; }
    public void setNumeroFactura(String numeroFactura) { this.numeroFactura = numeroFactura; }

    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }

    public Long getDias() { return dias; }
    public void setDias(Long dias) { this.dias = dias; }

    public Double getValorDia() { return valorDia; }
    public void setValorDia(Double valorDia) { this.valorDia = valorDia; }

    public Double getSubtotal() { return subtotal; }
    public void setSubtotal(Double subtotal) { this.subtotal = subtotal; }

    public Double getImpuestos() { return impuestos; }
    public void setImpuestos(Double impuestos) { this.impuestos = impuestos; }

    public Double getTotalPagar() { return totalPagar; }
    public void setTotalPagar(Double totalPagar) { this.totalPagar = totalPagar; }
}