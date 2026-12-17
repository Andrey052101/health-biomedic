package com.healthbiomedic.remisiones.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.AlquilerRepository;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;

/**
 * Quién puede ver un alquiler (y por tanto su remisión, su cuenta de cobro y los datos del paciente).
 * Los permisos van por id de cuenta, no por nombre. No necesita base de datos.
 */
class PermisosAlquilerTest {

    private final AlquilerRepository alquileres = mock(AlquilerRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final com.healthbiomedic.remisiones.repository.EmpresaRepository empresas =
            mock(com.healthbiomedic.remisiones.repository.EmpresaRepository.class);
    private final AlquilerService servicio = new AlquilerService(null, alquileres, null, null, usuarios, empresas);

    private static Alquiler alquiler(String cliente, Long clienteId, String doctor, Long doctorId) {
        Alquiler a = new Alquiler();
        a.setClienteNombre(cliente);
        a.setClienteId(clienteId);
        a.setDoctorNombre(doctor);
        a.setDoctorId(doctorId);
        return a;
    }

    private static Usuario usuario(long id, String nombre, String rol, String estado) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setNombreCompleto(nombre);
        u.setRol(rol);
        u.setEstado(estado);
        return u;
    }

    @Test
    void cadaCuentaVeSoloSusAlquileres() {
        Alquiler a = alquiler("Clinica Sur", 7L, "Dr. Gomez", 9L);
        assertTrue(servicio.puedeVer(a, "ADMIN", null));
        assertTrue(servicio.puedeVer(a, "CLIENTE", 7L));
        assertTrue(servicio.puedeVer(a, "DOCTOR", 9L));
        assertFalse(servicio.puedeVer(a, "CLIENTE", 8L));
        assertFalse(servicio.puedeVer(a, "CLIENTE", 9L), "el id de doctor no sirve con rol de cliente");
        assertFalse(servicio.puedeVer(a, null, 7L));
        assertFalse(servicio.puedeVer(a, "CLIENTE", null));
    }

    @Test
    void tenerElMismoNombreNoDaAcceso() {
        // Alquiler de "Clinica Sur" sin cuenta: nadie que no sea administrador lo ve, se llame como se llame
        Alquiler sinCuenta = alquiler("Clinica Sur", null, "Dr. Gomez", null);
        assertFalse(servicio.puedeVer(sinCuenta, "CLIENTE", 8L));
        assertFalse(servicio.puedeVer(sinCuenta, "DOCTOR", 8L));
    }

    @Test
    void soloSeVinculaAUnaCuentaAprobadaYUnica() {
        when(usuarios.findByNombreCompletoIgnoreCase("Clinica Sur"))
                .thenReturn(List.of(usuario(7, "Clinica Sur", Usuario.CLIENTE, Usuario.ACTIVO)));
        when(usuarios.findByNombreCompletoIgnoreCase("Pendiente"))
                .thenReturn(List.of(usuario(8, "Pendiente", Usuario.CLIENTE, Usuario.PENDIENTE)));
        when(usuarios.findByNombreCompletoIgnoreCase("Jefe"))
                .thenReturn(List.of(usuario(1, "Jefe", Usuario.SUPERADMIN, Usuario.ACTIVO)));

        assertEquals(7L, servicio.cuentaPorNombre(" Clinica Sur ", false));
        assertNull(servicio.cuentaPorNombre("Clinica Sur", true), "no es doctor");
        assertNull(servicio.cuentaPorNombre("Pendiente", false), "cuenta sin aprobar");
        assertNull(servicio.cuentaPorNombre("Jefe", false), "los administradores no se vinculan");
        assertNull(servicio.cuentaPorNombre("Nadie", false));
        assertNull(servicio.cuentaPorNombre(null, false));
    }

    @Test
    void nadiePuedePonerseElNombreDeOtroQueTieneAlquileres() {
        Usuario yo = usuario(8, "Clinica Norte", Usuario.CLIENTE, Usuario.ACTIVO);
        when(usuarios.findAll()).thenReturn(List.of(yo));
        when(alquileres.nombreUsadoPorOtro(eq("Clinica Sur"), eq(8L))).thenReturn(true);
        UsuarioService usuariosServicio = new UsuarioService(usuarios, alquileres, null, servicio);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> usuariosServicio.editarPerfil(yo, "Clinica Sur", null, null, null));
        assertTrue(e.getMessage().contains("otra persona"));
        assertEquals("Clinica Norte", yo.getNombreCompleto(), "el nombre no cambió");
        verify(usuarios, never()).save(any());
    }

    @Test
    void alCambiarseElNombreSoloSeRenombranSusPropiosAlquileres() {
        Usuario yo = usuario(8, "Clinica Norte", Usuario.CLIENTE, Usuario.ACTIVO);
        Alquiler mio = alquiler("Clinica Norte", 8L, null, null);
        when(usuarios.findAll()).thenReturn(List.of(yo));
        when(alquileres.findByClienteId(8L)).thenReturn(List.of(mio));
        when(alquileres.findByDoctorId(8L)).thenReturn(List.of());
        UsuarioService usuariosServicio = new UsuarioService(usuarios, alquileres, null, servicio);

        usuariosServicio.editarPerfil(yo, "Clinica Norte SAS", null, null, null);

        assertEquals("Clinica Norte SAS", mio.getClienteNombre());
        assertEquals(8L, mio.getClienteId(), "el alquiler sigue siendo de la misma cuenta");
        verify(alquileres, never()).findAll();
    }

    @Test
    void logisticaYContabilidadVenTodosLosAlquileres() {
        Alquiler a = alquiler("SUFASE", 7L, "Dr. X", 8L);
        org.junit.jupiter.api.Assertions.assertTrue(servicio.puedeVer(a, "LOGISTICA", 99L));
        org.junit.jupiter.api.Assertions.assertTrue(servicio.puedeVer(a, "CONTABILIDAD", 99L));
    }

    @Test
    void unClienteVinculadoAUnaEmpresaVeLosAlquileresDeEsaEmpresa() {
        Usuario u = usuario(50, "Ana de Sufase", "CLIENTE", "ACTIVO");
        u.setEmpresaId(3L);
        com.healthbiomedic.remisiones.model.Empresa e = new com.healthbiomedic.remisiones.model.Empresa();
        e.setNombre("SUFASE");
        org.mockito.Mockito.when(usuarios.findById(50L)).thenReturn(java.util.Optional.of(u));
        org.mockito.Mockito.when(empresas.findById(3L)).thenReturn(java.util.Optional.of(e));
        org.junit.jupiter.api.Assertions.assertTrue(servicio.puedeVer(alquiler("Sufase", 7L, null, null), "CLIENTE", 50L));
        org.junit.jupiter.api.Assertions.assertFalse(servicio.puedeVer(alquiler("RPM DENTAL", 9L, null, null), "CLIENTE", 50L));
        // Un doctor no gana acceso por la empresa
        org.junit.jupiter.api.Assertions.assertFalse(servicio.puedeVer(alquiler("Sufase", 7L, null, null), "DOCTOR", 50L));
    }
}
