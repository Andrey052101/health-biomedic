package com.healthbiomedic.remisiones.config;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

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

    private static final String PREFIJO_REF = "HB-";
    private static final String PENDIENTE = "POR-REGISTRAR";

    // Contenido de cada pieza como se guardaba antes (sirve para reconocer registros viejos y actualizarlos)
    private static final String ASPIRADOR =
            "Pedal / Caja / Pieza de mano (4 puntas / 4 capuchones) / Llave para torque / Maleta";
    private static final String MAYFIELD =
            "Adaptador de camilla / Arco / Adaptador de arco / Soporte doble para mesa";
    private static final String LEYLA =
            "2 brazos de guaya titanio / Doble sujetador de hueso / Adaptador de camilla + brazo / 2 espátulas";
    private static final String INSTRUMENTAL =
            "37 piezas / 5 bipolares (incluye cable)";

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
        sincronizarCatalogo();
    }

    /**
     * Crea el super admin inicial si todavía no existe (la clave se guarda cifrada).
     * Si la cuenta ya existía como ADMIN y aún no hay ningún super admin, la convierte en super admin.
     */
    private void crearAdministrador() {
        Usuario admin = usuarios.findByUsername(adminUsername);
        if (admin == null) {
            admin = new Usuario();
            admin.setNombreCompleto(adminNombre);
            admin.setUsername(adminUsername);
            String clave = adminPassword;
            if (clave == null || clave.isBlank()) {
                // Sin clave configurada no se usa una clave fija conocida: se genera una aleatoria
                byte[] b = new byte[12];
                new java.security.SecureRandom().nextBytes(b);
                clave = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(b);
                org.slf4j.LoggerFactory.getLogger(DataInitializer.class).warn(
                        "No hay app.admin.password configurada. Clave inicial generada para '{}': {}  (cámbiala al entrar)",
                        adminUsername, clave);
            }
            admin.setPassword(encoder.encode(clave));
            admin.setRol(Usuario.SUPERADMIN);
            admin.setEstado(Usuario.ACTIVO);
            admin.setFechaRegistro(LocalDateTime.now());
            usuarios.save(admin);
            return;
        }
        if (!usuarios.existsByRol(Usuario.SUPERADMIN) && Usuario.ADMIN.equals(admin.getRol())) {
            admin.setRol(Usuario.SUPERADMIN);
            admin.setEstado(Usuario.ACTIVO);
            usuarios.save(admin);
        }
    }

    /**
     * Una fila del catálogo, copiada del Excel "Remision_Equipos_Medicos 2026"
     * (hojas "Equipos" y "REF"), con los errores de escritura corregidos. Precio SIN IVA (la app suma el 19 % al facturar).
     * nombresAnteriores / contenidosAnteriores: como estaba guardado antes, para actualizarlo en la base.
     */
    private record Item(String ref, String nombre, String categoria, String contenido, double precio,
                        String placeholderViejo, List<String> nombresAnteriores, List<String> contenidosAnteriores) { }

    private static String unir(String... partes) {
        return String.join(" + ", partes);
    }

    private static Item item(String ref, String nombre, String categoria, String contenido, double precio,
                             String placeholderViejo, Object contenidoAnterior, String... nombresAnteriores) {
        List<String> contenidos = contenidoAnterior instanceof List<?> l
                ? l.stream().map(String::valueOf).toList()
                : List.of(String.valueOf(contenidoAnterior));
        return new Item(ref, nombre, categoria, contenido, precio, placeholderViejo,
                List.of(nombresAnteriores), contenidos);
    }

    private List<Item> catalogoReal() {
        List<Item> c = new ArrayList<>();
        c.add(item("1ASP", "1.ASPIRADOR ULTRASÓNICO SONOPET", "Neurocirugía",
                "Pedal / Caja / Pieza de mano (4 puntas / 4 capuchones) / Llave para torque / Maleta",
                2_500_000, PENDIENTE + "-1", ASPIRADOR,
                "Aspirador ultrasónico SONOPET", "1. Aspirador ultrasónico SONOPET"));
        c.add(item("2MAYF", "2.SOPORTE DE MAYFIELD", "Neurocirugía",
                "Adaptador de camilla / Arco / Adaptador de arco / Soporte doble para mesa",
                1_200_000, PENDIENTE + "-2", MAYFIELD,
                "Soporte de Mayfield", "2. Soporte de Mayfield"));
        c.add(item("3LEYLA", "3.BRAZO LEYLA RENEX", "Neurocirugía",
                "2 brazos de guaya titanio / Doble sujetador de hueso / Adaptador de camilla + brazo / 2 espátulas",
                1_800_000, PENDIENTE + "-3", LEYLA,
                "Brazo Leyla Renex", "3. Brazo Leyla Renex"));
        c.add(item("4COMBO", "4.COMBO MAYFIELD + LEYLA 4", "Combos",
                "Adaptador de camilla / Arco / Adaptador de arco / Soporte doble para mesa + 2 brazos de guaya titanio / Doble sujetador de hueso / Adaptador de camilla + brazo / 2 espátulas",
                2_800_000, null, unir(MAYFIELD, LEYLA),
                "Combo Mayfield + Leyla", "4. Combo Mayfield + Leyla"));
        c.add(item("5COMBO", "5.COMBO MAYFIELD +ASPIRADOR ULTRA SONICO 5", "Combos",
                "Pedal / Caja / Pieza de mano (4 puntas / 4 capuchones) / Llave para torque / Maleta+Adaptador de camilla / Arco / Adaptador de arco / Soporte doble para mesa",
                3_400_000, null, unir(ASPIRADOR, MAYFIELD),
                "Combo Mayfield + Aspirador ultrasónico", "5. Combo Mayfield + Aspirador ultrasónico"));
        c.add(item("6COMBO", "6.COMBO MAYFIELD+ INSTRUMENTAL MICROCIRUGIA 6", "Combos",
                "Adaptador de camilla / Arco / Adaptador de arco / Soporte doble para mesa+37 piezas / 5 bipolares (incluye cable)",
                2_800_000, null, unir(MAYFIELD, INSTRUMENTAL),
                "Combo Mayfield + Instrumental de microcirugía", "6. Combo Mayfield + Instrumental de microcirugía"));
        c.add(item("7COMBO", "7.COMBO ASPIRADOR + LEYLA 7", "Combos",
                "Pedal / Caja / Pieza de mano (4 puntas / 4 capuchones) / Llave para torque / Maleta+2 brazos de guaya titanio / Doble sujetador de hueso / Adaptador de camilla + brazo / 2 espátulas",
                4_300_000, null, unir(ASPIRADOR, LEYLA),
                "Combo Aspirador + Leyla", "7. Combo Aspirador + Leyla"));
        c.add(item("8COMBO", "8.COMBO ASPIRADOR + INSTRUMENTAL MICROCIRUGIA 8", "Combos",
                "Pedal / Caja / Pieza de mano (4 puntas / 4 capuchones) / Llave para torque / Maleta+37 piezas / 5 bipolares (incluye cable)",
                4_300_000, null, unir(ASPIRADOR, INSTRUMENTAL),
                "Combo Aspirador + Instrumental de microcirugía", "8. Combo Aspirador + Instrumental de microcirugía"));
        c.add(item("9COMBO", "9.COMBO LEYLA+ INSTRUMENTAL MICROCIRUGIA 9", "Combos",
                "37 piezas / 5 bipolares (incluye cable)+2 brazos de guaya titanio / Doble sujetador de hueso / Adaptador de camilla + brazo / 2 espátulas",
                3_400_000, null, unir(INSTRUMENTAL, LEYLA),
                "Combo Leyla + Instrumental de microcirugía", "9. Combo Leyla + Instrumental de microcirugía",
                "9.COMBO LEYALA+ INSTRUEMENTAL MICROCIRUGIA 9"));
        c.add(item("10COMBO", "10.COMBO ASPIRADOR +LEYLA+INSTRUMENTAL MICRO CIRUGIA  10", "Combos",
                "Pedal / Caja / Pieza de mano (4 puntas / 4 capuchones) / Llave para torque / Maleta+2 brazos de guaya titanio / Doble sujetador de hueso / Adaptador de camilla + brazo / 2 espátulas+37 piezas / 5 bipolares (incluye cable)",
                5_500_000, null, unir(ASPIRADOR, LEYLA, INSTRUMENTAL),
                "Combo Aspirador + Leyla + Instrumental de microcirugía", "10. Combo Aspirador + Leyla + Instrumental de microcirugía"));
        c.add(item("11COMBO", "11. COMBO MAYFIELD+ASPIRADOR ULTRA SONICO+LEYLA", "Combos",
                "Pedal / Caja / Pieza de mano (4 puntas / 4 capuchones) / Llave para torque / Maleta+Adaptador de camilla / Arco / Adaptador de arco / Soporte doble para mesa+2 brazos de guaya titanio / Doble sujetador de hueso / Adaptador de camilla + brazo / 2 espátulas",
                3_500_000, null, unir(ASPIRADOR, MAYFIELD, LEYLA),
                "Combo Mayfield + Aspirador + Leyla", "11. Combo Mayfield + Aspirador + Leyla"));
        c.add(item("12COMBO", "12.COMBO MAYFIELD+ASPIRADOR ULTRA SONICO +INSTRUMENTAL DE MICROCIRUGIA", "Combos",
                "Pedal / Caja / Pieza de mano (4 puntas / 4 capuchones) / Llave para torque / Maleta+Adaptador de camilla / Arco / Adaptador de arco / Soporte doble para mesa+37 piezas / 5 bipolares (incluye cable)",
                5_000_000, null, List.of(unir(ASPIRADOR, MAYFIELD, INSTRUMENTAL),
                        "Pedal / Caja / Pieza de mano (4 puntas / 4 capuchones) / Llave para torque / Maleta+Adaptador de camilla / Arco / Adaptador de arco / Soporte doble para mesa37 piezas / 5 bipolares (incluye cable)"),
                "Combo Mayfield + Aspirador + Instrumental de microcirugía", "12. Combo Mayfield + Aspirador + Instrumental de microcirugía"));
        c.add(item("13COMBO", "13.COMBO NEURO", "Combos",
                "Pedal / Caja / Pieza de mano (4 puntas / 4 capuchones) / Llave para torque / Maleta+Adaptador de camilla / Arco / Adaptador de arco / Soporte doble para mesa+2 brazos de guaya titanio / Doble sujetador de hueso / Adaptador de camilla + brazo / 2 espátulas+37 piezas / 5 bipolares (incluye cable)",
                6_800_000, null, unir(ASPIRADOR, MAYFIELD, LEYLA, INSTRUMENTAL),
                "Combo Neuro", "13. Combo Neuro (Mayfield + Aspirador + Leyla + Instrumental)"));
        c.add(item("MICRO", "14.INSTRUMENTAL DE MICROCIRUGÍA", "Microcirugía",
                "37 piezas / 5 bipolares (incluye cable)+ caja",
                1_800_000, PENDIENTE + "-4", INSTRUMENTAL + " + caja",
                "Instrumental de microcirugía", "14. Instrumental de microcirugía"));
        return c;
    }

    /**
     * Deja el inventario con el catálogo del Excel.
     * - Si el equipo ya existe (serial HB-xxx) solo se le pone el nombre y el contenido del Excel
     *   cuando todavía tiene los de una versión anterior del catálogo. Si alguien los cambió
     *   desde el panel, se respetan.
     * - Si existe un equipo de ejemplo equivalente (POR-REGISTRAR-n) se actualiza en el mismo registro,
     *   para no perder los alquileres que ya lo usan.
     * - Si no existe, se crea.
     */
    private void sincronizarCatalogo() {
        List<Equipo> actuales = equipos.findAll();

        for (Item it : catalogoReal()) {
            String serial = PREFIJO_REF + it.ref();

            Equipo existente = actuales.stream()
                    .filter(e -> serial.equals(e.getCodigoSerial()))
                    .findFirst().orElse(null);
            if (existente != null) {
                boolean cambio = false;
                if (it.nombresAnteriores().contains(existente.getNombre())) {
                    existente.setNombre(it.nombre());
                    cambio = true;
                }
                if (it.contenidosAnteriores().contains(existente.getDescripcion())) {
                    existente.setDescripcion(it.contenido());
                    cambio = true;
                }
                if (cambio) {
                    equipos.save(existente);
                }
                continue;
            }

            Equipo e = null;
            if (it.placeholderViejo() != null) {
                e = actuales.stream()
                        .filter(x -> it.placeholderViejo().equals(x.getCodigoSerial()))
                        .findFirst().orElse(null);
            }
            boolean adoptado = e != null;
            if (!adoptado) {
                e = new Equipo();
                e.setInvima(PENDIENTE);
            }

            e.setNombre(it.nombre());
            e.setCategoria(it.categoria());
            e.setDescripcion(it.contenido());
            e.setCodigoSerial(serial);
            e.setPrecioPorDia(it.precio());
            if (adoptado && (e.getInvima() == null || e.getInvima().isBlank())) {
                e.setInvima(PENDIENTE);
            }
            equipos.save(e);
        }
    }
}
