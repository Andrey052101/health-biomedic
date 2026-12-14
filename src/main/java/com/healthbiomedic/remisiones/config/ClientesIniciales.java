package com.healthbiomedic.remisiones.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.healthbiomedic.remisiones.model.Empresa;
import com.healthbiomedic.remisiones.repository.EmpresaRepository;

/**
 * Deja precargado el cliente tercerizado SUFASE la primera vez (con datos de ejemplo que se
 * cambian en "Clientes"). Si existe static/img/clientes/sufase.png y SUFASE aún no tiene logo, lo pone.
 */
@Component
@Order(110)
public class ClientesIniciales implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ClientesIniciales.class);
    private static final String LOGO_SUFASE = "static/img/clientes/sufase.png";

    private final EmpresaRepository clientes;
    private final com.healthbiomedic.remisiones.repository.HistorialCambioRepository historial;

    public ClientesIniciales(EmpresaRepository clientes,
                             com.healthbiomedic.remisiones.repository.HistorialCambioRepository historial) {
        this.clientes = clientes;
        this.historial = historial;
    }

    @Override
    public void run(String... args) {
        try {
            Empresa sufase = clientes.findAll().stream()
                    .filter(e -> "SUFASE".equalsIgnoreCase(e.getNombre())).findFirst().orElse(null);
            // Solo la primera vez: si ya se manejaron clientes (crear/editar/eliminar), no se vuelve a crear
            if (sufase == null && clientes.count() == 0 && !historial.existsByAccionStartingWith("CLI_")) {
                sufase = new Empresa();
                sufase.setNombre("SUFASE");
                // Datos de ejemplo: se reemplazan por los reales en la sección "Clientes"
                sufase.setNit("900.000.000-0");
                sufase.setDireccion("Dirección por actualizar");
                sufase.setCiudad("Bogotá D.C.");
                sufase.setTelefono("300 000 0000");
                sufase.setEmail("contacto@sufase.com");
                log.info("Cliente SUFASE precargado con datos de ejemplo.");
            }
            if (sufase != null && sufase.getLogo() == null) {
                ClassPathResource logo = new ClassPathResource(LOGO_SUFASE);
                if (logo.exists()) {
                    sufase.setLogo(logo.getContentAsByteArray());
                    sufase.setLogoTipo("image/png");
                }
            }
            if (sufase != null) {
                clientes.save(sufase);
            }
        } catch (Exception e) {
            log.warn("No se pudo precargar el cliente SUFASE: {}", e.getMessage());
        }
    }
}
