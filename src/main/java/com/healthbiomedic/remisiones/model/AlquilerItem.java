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

    /**
     * Piezas del equipo copiadas al momento de alquilar: si después se cambia el inventario,
     * las remisiones ya hechas no cambian.
     */
    @jakarta.persistence.Column(length = 4000)
    private String piezas;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Alquiler getAlquiler() { return alquiler; }
    public void setAlquiler(Alquiler alquiler) { this.alquiler = alquiler; }

    public Equipo getEquipo() { return equipo; }
    public void setEquipo(Equipo equipo) { this.equipo = equipo; }

    public Double getValorDia() { return valorDia; }
    public void setValorDia(Double valorDia) { this.valorDia = valorDia; }

    public String getPiezas() { return piezas; }
    public void setPiezas(String piezas) { this.piezas = piezas; }

    /** Piezas congeladas; si el alquiler es anterior a esta función, las del inventario. */
    public java.util.List<Piezas.Pieza> getListaPiezas() {
        return piezas != null ? Piezas.leer(piezas) : (equipo == null ? java.util.List.of() : equipo.getListaPiezas());
    }
}