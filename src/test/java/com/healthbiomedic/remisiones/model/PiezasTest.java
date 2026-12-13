package com.healthbiomedic.remisiones.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class PiezasTest {

    @Test
    void escribeYLeeLaLista() {
        String t = Piezas.escribir(Arrays.asList("10", "x", "3", "2"),
                Arrays.asList("Pinza bayoneta", "Separador", "  ", "Tijera | curva"));
        assertEquals("10|Pinza bayoneta\n1|Separador\n2|Tijera / curva", t);
        List<Piezas.Pieza> l = Piezas.leer(t);
        assertEquals(3, l.size());
        assertEquals(new Piezas.Pieza(10, "Pinza bayoneta"), l.get(0));
        assertEquals(new Piezas.Pieza(2, "Tijera / curva"), l.get(2));
    }

    @Test
    void listaVaciaQuedaEnNulo() {
        assertNull(Piezas.escribir(List.of(), List.of()));
        assertEquals(0, Piezas.leer(null).size());
    }

    @Test
    void lasPiezasDelAlquilerNoCambianSiCambiaElInventario() {
        Equipo e = new Equipo();
        e.setNombre("Instrumental base de cráneo");
        e.setPiezas("10|Pinza bayoneta");
        Alquiler a = new Alquiler();
        a.agregarItem(e, 100000.0);
        e.setPiezas("5|Pinza bayoneta\n2|Separador");
        assertEquals(List.of(new Piezas.Pieza(10, "Pinza bayoneta")), a.getItems().get(0).getListaPiezas());
    }
}
