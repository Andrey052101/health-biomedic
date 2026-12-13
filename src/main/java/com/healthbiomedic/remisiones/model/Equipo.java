package com.healthbiomedic.remisiones.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

@Entity
public class Equipo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "El nombre del equipo es obligatorio.")
    private String nombre;

    @NotBlank(message = "El número de serie es obligatorio.")
    @Column(unique = true)
    private String codigoSerial;

    @NotBlank(message = "El registro INVIMA es obligatorio.")
    private String invima;

    @NotBlank(message = "La categoría es obligatoria.")
    private String categoria;

    @Size(max = 600, message = "La descripción no puede superar 600 caracteres.")
    @Column(length = 600)
    private String descripcion;

    @NotNull(message = "El precio por día es obligatorio.")
    @PositiveOrZero(message = "El precio por día no puede ser negativo.")
    private Double precioPorDia;

    /** Lo que costó el equipo (inventario de la empresa; no sale en los documentos). */
    @PositiveOrZero(message = "El valor de compra no puede ser negativo.")
    private Double valorCompra;

    /** Piezas que lleva el equipo, una por línea: "cantidad|nombre" (ver Piezas). */
    @Column(length = 4000)
    private String piezas;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getCodigoSerial() { return codigoSerial; }
    public void setCodigoSerial(String codigoSerial) { this.codigoSerial = codigoSerial; }

    public String getInvima() { return invima; }
    public void setInvima(String invima) { this.invima = invima; }

    public String getCategoria() { return categoria; }
    public void setCategoria(String categoria) { this.categoria = categoria; }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public Double getPrecioPorDia() { return precioPorDia; }
    public void setPrecioPorDia(Double precioPorDia) { this.precioPorDia = precioPorDia; }

    public Double getValorCompra() { return valorCompra; }
    public void setValorCompra(Double valorCompra) { this.valorCompra = valorCompra; }

    public int getUnidadesPiezas() { return getListaPiezas().stream().mapToInt(Piezas.Pieza::cantidad).sum(); }

    public String getPiezas() { return piezas; }
    public void setPiezas(String piezas) { this.piezas = piezas; }

    public java.util.List<Piezas.Pieza> getListaPiezas() { return Piezas.leer(piezas); }
}