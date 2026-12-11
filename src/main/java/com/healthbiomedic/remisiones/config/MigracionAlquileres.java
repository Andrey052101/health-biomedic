package com.healthbiomedic.remisiones.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Los alquileres antiguos tenían un solo equipo en la columna alquiler.equipo_id.
 * Esto lo copia a alquiler_item (con la tarifa de su factura) y deja la columna vacía.
 */
@Component
@Order(1)
public class MigracionAlquileres implements CommandLineRunner {

    private final JdbcTemplate jdbc;

    public MigracionAlquileres(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        try {
            int copiados = jdbc.update("""
                    INSERT INTO alquiler_item (alquiler_id, equipo_id, valor_dia)
                    SELECT a.id, a.equipo_id, COALESCE(f.valor_dia, 0)
                    FROM alquiler a
                    LEFT JOIN factura f ON f.alquiler_id = a.id
                    WHERE a.equipo_id IS NOT NULL
                      AND NOT EXISTS (SELECT 1 FROM alquiler_item i WHERE i.alquiler_id = a.id)
                    """);
            jdbc.update("UPDATE alquiler SET equipo_id = NULL WHERE equipo_id IS NOT NULL");
            if (copiados > 0) {
                System.out.println("Migración: " + copiados + " alquiler(es) pasaron al formato de varios equipos.");
            }
        } catch (Exception e) {
            // Base nueva: la columna antigua no existe y no hay nada que migrar.
        }
    }
}