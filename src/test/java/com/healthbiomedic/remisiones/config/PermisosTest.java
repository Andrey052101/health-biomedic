package com.healthbiomedic.remisiones.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** La matriz de permisos por rol: lo que cada uno puede y NO puede hacer. */
class PermisosTest {

    private static Permisos p(String rol) {
        return new Permisos(rol);
    }

    @Test
    void soloElSuperAdminCambiaTarifasYBorraDefinitivamente() {
        assertTrue(p("SUPERADMIN").isTarifas());
        assertTrue(p("SUPERADMIN").isBorrarDefinitivo());
        assertFalse(p("ADMIN").isTarifas());
        assertFalse(p("ADMIN").isBorrarDefinitivo());
        assertTrue(p("ADMIN").isCancelar());
    }

    @Test
    void doctorYLogisticaNuncaVenPlata() {
        for (String r : new String[]{"DOCTOR", "LOGISTICA"}) {
            assertFalse(p(r).isVerPlata(), r);
            assertFalse(p(r).isPagos(), r);
            assertFalse(p(r).isTablero(), r);
        }
        assertTrue(p("CONTABILIDAD").isVerPlata());
        assertTrue(p("CLIENTE").isVerPlata());
    }

    @Test
    void laCedulaDelPacienteNoLaVenLogisticaNiContabilidad() {
        assertFalse(p("LOGISTICA").isVerCedula());
        assertFalse(p("CONTABILIDAD").isVerCedula());
        assertTrue(p("DOCTOR").isVerCedula());
        assertTrue(p("ADMIN").isVerCedula());
    }

    @Test
    void cadaRolEntraSoloASusRutasDeAdministracion() {
        assertTrue(p("LOGISTICA").puedeEntrar("/admin/inventario"));
        assertTrue(p("LOGISTICA").puedeEntrar("/admin/equipos/4/piezas"));
        assertTrue(p("LOGISTICA").puedeEntrar("/admin/alquiler/9/logistica"));
        assertFalse(p("LOGISTICA").puedeEntrar("/admin/tablero"));
        assertFalse(p("LOGISTICA").puedeEntrar("/admin/equipos"));
        assertFalse(p("LOGISTICA").puedeEntrar("/admin/alquiler/9/pago"));

        assertTrue(p("CONTABILIDAD").puedeEntrar("/admin/tablero"));
        assertTrue(p("CONTABILIDAD").puedeEntrar("/admin/alquiler/9/pago"));
        assertFalse(p("CONTABILIDAD").puedeEntrar("/admin/inventario"));
        assertFalse(p("CONTABILIDAD").puedeEntrar("/admin/usuarios"));
        assertFalse(p("CONTABILIDAD").puedeEntrar("/admin/historial"));

        assertFalse(p("CLIENTE").puedeEntrar("/admin/tablero"));
        assertFalse(p("DOCTOR").puedeEntrar("/admin/inventario"));
        assertFalse(p(null).puedeEntrar("/admin/tablero"));
        assertTrue(p("ADMIN").puedeEntrar("/admin/usuarios"));
    }

    @Test
    void soloLaOficinaYElClienteCrean() {
        assertTrue(p("ADMIN").isCrear());
        assertTrue(p("CLIENTE").isCrear());
        assertFalse(p("DOCTOR").isCrear());
        assertFalse(p("LOGISTICA").isCrear());
        assertFalse(p("CONTABILIDAD").isCrear());
        assertEquals("/admin/tablero", p("CONTABILIDAD").inicio());
        assertEquals("/alquileres", p("LOGISTICA").inicio());
    }
}
