package com.healthbiomedic.remisiones.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.healthbiomedic.remisiones.service.AlquilerService;

/**
 * Al arrancar, vincula a su cuenta (por id) los alquileres que todavía no la tienen.
 * Sirve para los alquileres creados antes de este cambio, cuando el dueño se reconocía por el nombre.
 * Es seguro repetirlo: solo toca alquileres sin cuenta, y nadie puede ponerse a sí mismo un nombre
 * que ya figure en alquileres de otra cuenta (ver UsuarioService).
 */
@Component
@Order(100)
public class VinculoAlquileres implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(VinculoAlquileres.class);

    private final AlquilerService alquileres;

    public VinculoAlquileres(AlquilerService alquileres) {
        this.alquileres = alquileres;
    }

    @Override
    public void run(String... args) {
        int n = alquileres.vincularSinCuenta();
        if (n > 0) {
            log.info("Se vincularon {} alquiler(es) a la cuenta de su cliente o doctor.", n);
        }
    }
}
