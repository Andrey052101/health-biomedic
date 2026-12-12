package com.healthbiomedic.remisiones.model;

import java.time.LocalDateTime;

import jakarta.persistence.*;

/**
 * Persona con acceso a la aplicación.
 *
 * Roles:
 *   SUPERADMIN  dueño de la cuenta: todo lo del administrador + gestionar administradores. No se puede desactivar.
 *   ADMIN       administra alquileres, inventario y usuarios (aprueba y asigna Doctor o Cliente).
 *   DOCTOR      reserva a su nombre y ve solo sus alquileres.
 *   CLIENTE     empresa cliente (p. ej. IMPLAMEQ): reserva a nombre de la empresa y ve solo sus alquileres.
 *
 * Estados: PENDIENTE (se registró y espera aprobación), ACTIVO, INACTIVO.
 */
@Entity
@Table(name = "usuarios")
public class Usuario {

    public static final String SUPERADMIN = "SUPERADMIN";
    public static final String ADMIN = "ADMIN";
    public static final String DOCTOR = "DOCTOR";
    public static final String CLIENTE = "CLIENTE";

    public static final String PENDIENTE = "PENDIENTE";
    public static final String ACTIVO = "ACTIVO";
    public static final String INACTIVO = "INACTIVO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String nombreCompleto;
    private String username;
    private String password;
    private String rol;

    private String estado;
    /** Prueba de la autorización de tratamiento de datos (Ley 1581): cuándo, qué versión y por qué medio. */
    private java.time.LocalDateTime datosAutorizadosEn;
    private String datosAutorizacion;

    /** Identificador de la cuenta de Google vinculada (campo "sub" del token). */
    private String googleId;
    private String documento;   // cédula o NIT
    private String email;
    private String telefono;
    private LocalDateTime fechaRegistro;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNombreCompleto() { return nombreCompleto; }
    public void setNombreCompleto(String nombreCompleto) { this.nombreCompleto = nombreCompleto; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getRol() { return rol; }
    public void setRol(String rol) { this.rol = rol; }
public java.time.LocalDateTime getDatosAutorizadosEn() { return datosAutorizadosEn; }
    public void setDatosAutorizadosEn(java.time.LocalDateTime d) { this.datosAutorizadosEn = d; }
    public String getDatosAutorizacion() { return datosAutorizacion; }
    public void setDatosAutorizacion(String d) { this.datosAutorizacion = d; }
    public String getGoogleId() { return googleId; }
    public void setGoogleId(String googleId) { this.googleId = googleId; }
        public String getDocumento() { return documento; }
    public void setDocumento(String documento) { this.documento = documento; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }
    public void setEstado(String estado) { this.estado = estado; }

    /** Las cuentas creadas antes de existir este campo se consideran activas. */
    public String getEstado() {
        return (estado == null || estado.isBlank()) ? ACTIVO : estado;
    }

    public boolean isActivo() { return ACTIVO.equals(getEstado()); }
    public boolean isPendiente() { return PENDIENTE.equals(getEstado()); }
    public boolean isSuperAdmin() { return SUPERADMIN.equals(rol); }

    /** SUPERADMIN y ADMIN administran la aplicación. */
    public boolean isAdministrador() { return SUPERADMIN.equals(rol) || ADMIN.equals(rol); }

    /** Rol que se guarda en la sesión: los dos tipos de administrador entran como ADMIN. */
    public String getRolSesion() { return isAdministrador() ? ADMIN : rol; }

    /** Nombre del rol para mostrar en pantalla. */
    public String getRolNombre() {
        if (rol == null) {
            return "-";
        }
        return switch (rol) {
            case SUPERADMIN -> "Super admin";
            case ADMIN -> "Administrador";
            case CLIENTE -> "Cliente";
            default -> "Doctor";
        };
    }
}
