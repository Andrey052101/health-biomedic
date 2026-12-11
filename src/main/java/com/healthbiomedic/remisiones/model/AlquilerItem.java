package com.healthbiomedic.remisiones.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

/** Un equipo dentro de un alquiler, con la tarifa por día congelada al momento de alquilar. */
@Entity
public class AlquilerItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private Alquiler alquiler;

    @ManyToOne(optional = false)
    private Equipo equipo;

    private Double valorDia;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Alquiler getAlquiler() { return alquiler; }
    public void setAlquiler(Alquiler alquiler) { this.alquiler = alquiler; }

    public Equipo getEquipo() { return equipo; }
    public void setEquipo(Equipo equipo) { this.equipo = equipo; }

    public Double getValorDia() { return valorDia; }
    public void setValorDia(Double valorDia) { this.valorDia = valorDia; }
}