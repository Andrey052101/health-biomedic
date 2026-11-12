package com.healthbiomedic.remisiones.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.healthbiomedic.remisiones.model.Equipo;
import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.EquipoRepository;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;

@Component
public class DataInitializer implements CommandLineRunner {

    private final EquipoRepository equipos;
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final String adminUsername;
    private final String adminPassword;
    private final String adminNombre;

    public DataInitializer(EquipoRepository equipos,
                           UsuarioRepository usuarios,
                           PasswordEncoder encoder,
                           @Value("${app.admin.username:admin}") String adminUsername,
                           @Value("${app.admin.password:}") String adminPassword,
                           @Value("${app.admin.nombre:Administrador Health Biomedic}") String adminNombre) {
        this.equipos = equipos;
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
        this.adminNombre = adminNombre;
    }

    @Override
    public void run(String... args) {
        crearAdministrador();
        crearCatalogo();
    }

    /** Crea el administrador inicial solo si todavía no existe. La clave se guarda cifrada. */
    private void crearAdministrador() {
        if (usuarios.existsByUsername(adminUsername)) {
            return;
        }
        Usuario admin = new Usuario();
        admin.setNombreCompleto(adminNombre);
        admin.setUsername(adminUsername);
        admin.setPassword(encoder.encode(adminPassword));
        admin.setRol("ADMIN");
        usuarios.save(admin);
    }

    /** Catálogo inicial tomado del folleto. Las tarifas quedan en 0: el administrador las define en el panel. */
    private void crearCatalogo() {
        if (equipos.count() > 0) {
            return;
        }

        String[][] catalogo = {
                {"Aspirador ultrasónico SONOPET®", "Neurocirugía",
                        "Sistema de aspiración ultrasónica de alta precisión para neurocirugía. "
                                + "Fragmenta y aspira tejido de forma selectiva, preservando estructuras delicadas."},
                {"Sistema de fijación craneal Mayfield®", "Neurocirugía",
                        "Sistema de inmovilización craneal (Skull Clamp) para procedimientos neuroquirúrgicos. "
                                + "Fijación firme y estable de la cabeza del paciente."},
                {"Brazo de retracción Leyla®", "Neurocirugía",
                        "Sistema de retracción autoestática: brazo articulado que sostiene retractores quirúrgicos "
                                + "de forma estable y ajustable, mejorando la visibilidad del campo operatorio."},
                {"Instrumental de microcirugía", "Microcirugía",
                        "Conjunto de instrumentos de alta precisión para microcirugía y neurocirugía, "
                                + "fabricados con materiales de calidad médica."},
                {"Pinzas bipolares", "Electrocirugía",
                        "Instrumental para electrocirugía, usado en la coagulación controlada de tejidos "
                                + "durante procedimientos quirúrgicos."}
        };

        int n = 1;
        for (String[] item : catalogo) {
            Equipo e = new Equipo();
            e.setNombre(item[0]);
            e.setCategoria(item[1]);
            e.setDescripcion(item[2]);
            e.setCodigoSerial("POR-REGISTRAR-" + n);
            e.setInvima("POR-REGISTRAR-" + n);
            e.setPrecioPorDia(0.0);
            equipos.save(e);
            n++;
        }
    }
}