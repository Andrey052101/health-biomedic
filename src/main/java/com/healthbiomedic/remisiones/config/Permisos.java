package com.healthbiomedic.remisiones.config;

import com.healthbiomedic.remisiones.model.Usuario;

import jakarta.servlet.http.HttpSession;

/**
 * QUÉ PUEDE HACER CADA ROL. Es el único lugar donde se decide; controladores y pantallas lo consultan.
 *
 * Reglas generales:
 *  - Mínimo acceso: cada quien ve solo lo de su trabajo.
 *  - La plata (precios, cuentas de cobro, cartera) la ven super admin, administrador y contabilidad;
 *    el cliente solo la suya. Doctor y logística nunca.
 *  - Cédula y EPS del paciente: administradores, el cliente del alquiler y su doctor. Logística y contabilidad no.
 *  - No se borra: se cancela con motivo. Solo el super admin borra definitivamente.
 *  - El historial no lo puede borrar nadie.
 */
public record Permisos(String rol) {

    public static Permisos de(Usuario u) {
        return new Permisos(u == null ? null : u.getRol());
    }

    /** Desde la sesión (LoginInterceptor la actualiza en cada petición con el rol real). */
    public static Permisos de(HttpSession s) {
        return new Permisos(s == null ? null : (String) s.getAttribute("rolReal"));
    }

    public boolean isSuperAdmin() { return Usuario.SUPERADMIN.equals(rol); }
    public boolean isAdministrador() { return isSuperAdmin() || Usuario.ADMIN.equals(rol); }
    public boolean isLogistica() { return Usuario.LOGISTICA.equals(rol); }
    public boolean isContabilidad() { return Usuario.CONTABILIDAD.equals(rol); }
    public boolean isCliente() { return Usuario.CLIENTE.equals(rol); }
    public boolean isDoctor() { return Usuario.DOCTOR.equals(rol); }

    /** Personal interno: ve los alquileres de todos los clientes. */
    public boolean isVerTodos() { return isAdministrador() || isLogistica() || isContabilidad(); }
    /** Precios, totales y cuentas de cobro (el cliente, solo de lo suyo). */
    public boolean isVerPlata() { return isAdministrador() || isContabilidad() || isCliente(); }
    public boolean isVerCedula() { return isAdministrador() || isCliente() || isDoctor(); }
    public boolean isCrear() { return isAdministrador() || isCliente(); }
    public boolean isEditar() { return isAdministrador(); }
    public boolean isConfirmar() { return isAdministrador(); }
    public boolean isCancelar() { return isAdministrador(); }
    public boolean isBorrarDefinitivo() { return isSuperAdmin(); }
    /** Marcar entregado y devuelto. */
    public boolean isMoverLogistica() { return isAdministrador() || isLogistica(); }
    public boolean isPagos() { return isAdministrador() || isContabilidad(); }
    public boolean isTablero() { return isAdministrador() || isContabilidad(); }
    public boolean isInventario() { return isAdministrador() || isLogistica(); }
    public boolean isTarifas() { return isSuperAdmin(); }
    public boolean isVerTarifas() { return isAdministrador(); }
    public boolean isClientes() { return isAdministrador(); }
    public boolean isHistorial() { return isAdministrador(); }
    public boolean isUsuarios() { return isAdministrador(); }
    /** Documentos a nombre de otra empresa o remisión sin precios a elección. */
    public boolean isDocsOtraEmpresa() { return isAdministrador(); }

    /**
     * ¿Puede entrar a esta ruta /admin/...? Las demás rutas las revisa cada controlador.
     */
    public boolean puedeEntrar(String ruta) {
        if (isAdministrador()) {
            return !ruta.startsWith("/admin/usuarios") || isUsuarios();
        }
        if (isLogistica()) {
            return ruta.equals("/admin/inventario")
                    || ruta.matches("/admin/equipos/\\d+/(piezas|inventario)")
                    || ruta.matches("/admin/alquiler/\\d+/logistica");
        }
        if (isContabilidad()) {
            return ruta.startsWith("/admin/tablero") || ruta.startsWith("/admin/estudio")
                    || ruta.startsWith("/admin/exportar") || ruta.matches("/admin/alquiler/\\d+/pago");
        }
        return false;
    }

    /** Página de inicio de cada rol. */
    public String inicio() {
        if (isAdministrador()) {
            return "/";
        }
        if (isContabilidad()) {
            return "/admin/tablero";
        }
        if (isLogistica()) {
            return "/alquileres";
        }
        return "/mis-alquileres";
    }
}
