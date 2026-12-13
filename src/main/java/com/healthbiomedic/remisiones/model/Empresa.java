package com.healthbiomedic.remisiones.model;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;

/**
 * Cliente (empresa) con sus datos guardados, para llenar el alquiler de una vez.
 * Si trabaja con Health Biomedic de forma tercerizada, puede tener su logo: la remisión
 * y la cuenta de cobro pueden salir a su nombre. Si no se escoge, salen a nombre de Health Biomedic.
 */
@Entity
public class Empresa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 30)
    private String nit;

    @Column(length = 160)
    private String direccion;

    @Column(length = 60)
    private String ciudad;

    @Column(length = 40)
    private String telefono;

    @Column(length = 120)
    private String email;

    /** Clínica u hospital donde suele recibir los equipos (se propone al alquilar). */
    @Column(length = 160)
    private String clinica;

    /** Logo en PNG o JPG (máximo 1 MB). */
    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(length = 1_100_000)
    private byte[] logo;

    @Column(length = 20)
    private String logoTipo;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getNit() { return nit; }
    public void setNit(String nit) { this.nit = nit; }
    public String getDireccion() { return direccion; }
    public void setDireccion(String direccion) { this.direccion = direccion; }
    public String getCiudad() { return ciudad; }
    public void setCiudad(String ciudad) { this.ciudad = ciudad; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getClinica() { return clinica; }
    public void setClinica(String clinica) { this.clinica = clinica; }
    public byte[] getLogo() { return logo; }
    public void setLogo(byte[] logo) { this.logo = logo; }
    public String getLogoTipo() { return logoTipo; }
    public void setLogoTipo(String logoTipo) { this.logoTipo = logoTipo; }
    public boolean isTieneLogo() { return logoTipo != null; }
}
