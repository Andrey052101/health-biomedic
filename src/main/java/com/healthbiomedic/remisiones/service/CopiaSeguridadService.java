package com.healthbiomedic.remisiones.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Copias de seguridad automáticas de la base de datos MySQL.
 *
 * - Todos los días a las 2:00 a. m. (app.backup.cron) se ejecuta mysqldump y se guarda un archivo
 *   comprimido "healthbiomedic_AAAA-MM-DD_HHmm.sql.gz" en app.backup.carpeta.
 * - Al arrancar la app, si hoy todavía no hay copia, se hace una de inmediato.
 * - Se conservan las copias de los últimos app.backup.dias días; las más antiguas se borran.
 *
 * La contraseña de la base de datos se pasa por variable de entorno (MYSQL_PWD), nunca en la línea de comandos.
 * Si app.backup.cifrado tiene una clave, la copia se guarda cifrada (".sql.gz.enc", ver CifradoCopia).
 * Para restaurar:  (descifrar con CifradoCopia si es .enc), descomprimir el .gz y ejecutar  mysql -u root healthbiomedic < archivo.sql
 */
@Service
public class CopiaSeguridadService {

    private static final Logger log = LoggerFactory.getLogger(CopiaSeguridadService.class);
    private static final String PREFIJO = "healthbiomedic_";

    private final boolean activo;
    private final Path carpeta;
    private final String mysqldump;
    private final int dias;
    private final String url;
    private final String usuario;
    private final String clave;
    private final NotificacionService avisos;
    private final String claveCifrado;

    public CopiaSeguridadService(NotificacionService avisos,
                                 @Value("${app.backup.activo:true}") boolean activo,
                                 @Value("${app.backup.carpeta:${user.home}/healthbiomedic-copias}") String carpeta,
                                 @Value("${app.backup.mysqldump:mysqldump}") String mysqldump,
                                 @Value("${app.backup.dias:30}") int dias,
                                 @Value("${spring.datasource.url}") String url,
                                 @Value("${spring.datasource.username}") String usuario,
                                 @Value("${spring.datasource.password:}") String clave,
                                 @Value("${app.backup.cifrado:}") String claveCifrado) {
        this.claveCifrado = claveCifrado == null ? "" : claveCifrado.trim();
        this.activo = activo;
        this.carpeta = Path.of(carpeta);
        this.mysqldump = mysqldump;
        this.dias = Math.max(1, dias);
        this.url = url;
        this.usuario = usuario;
        this.clave = clave;
        this.avisos = avisos;
    }

    public Path getCarpeta() {
        return carpeta;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void alIniciar() {
        if (!activo) {
            log.info("Copias de seguridad desactivadas (app.backup.activo=false).");
            return;
        }
        Path ultima = ultimaCopia();
        if (claveCifrado.isEmpty()) {
            log.warn("Las copias de seguridad se guardan SIN cifrar: pon una clave en app.backup.cifrado.");
        }
        boolean hayDeHoy = ultima != null && ultima.getFileName().toString().startsWith(PREFIJO + LocalDate.now());
        if (hayDeHoy) {
            try {
                verificar(ultima, claveCifrado);
            } catch (IOException e) {
                log.warn("La copia de hoy no sirve para restaurar ({}); se hace una nueva.", e.getMessage());
                hayDeHoy = false;
            }
        }
        if (!hayDeHoy) {
            new Thread(this::copiaProgramada, "copia-inicial").start();
        }
    }

    @Scheduled(cron = "${app.backup.cron:0 0 2 * * *}")
    public void copiaProgramada() {
        if (!activo) {
            return;
        }
        try {
            Path archivo = hacerCopia();
            log.info("Copia de seguridad creada: {}", archivo);
            borrarAntiguas();
        } catch (Exception e) {
            log.error("FALLÓ la copia de seguridad de la base de datos: {}", e.getMessage());
            avisos.copiaFallida(e.getMessage());
        }
    }

    /** Hace una copia ahora y devuelve el archivo creado. */
    public synchronized Path hacerCopia() throws IOException, InterruptedException {
        // jdbc:mysql://127.0.0.1:3306/healthbiomedic?...
        URI u = URI.create(url.substring("jdbc:".length()));
        String host = u.getHost() == null ? "127.0.0.1" : u.getHost();
        int puerto = u.getPort() == -1 ? 3306 : u.getPort();
        String base = u.getPath().replaceFirst("^/", "");

        Files.createDirectories(carpeta);
        String nombre = PREFIJO + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm")) + ".sql.gz";
        Path destino = carpeta.resolve(nombre);
        Path temporal = carpeta.resolve(nombre + ".parcial");
        Path sql = carpeta.resolve(nombre + ".sql.parcial");

        ProcessBuilder pb = new ProcessBuilder(List.of(mysqldump,
                "--host=" + host, "--port=" + puerto, "--user=" + usuario,
                "--single-transaction", "--routines", "--triggers", "--no-tablespaces",
                // Sin esto la copia trae una línea GTID_PURGED que hace FALLAR la restauración
                "--set-gtid-purged=OFF",
                "--default-character-set=utf8mb4", base));
        pb.environment().put("MYSQL_PWD", clave);
        Path errores = carpeta.resolve("ultimo_error_mysqldump.txt");
        pb.redirectError(errores.toFile());
        pb.redirectOutput(sql.toFile());   // a un archivo: si mysqldump se cuelga, el tiempo límite sí aplica
        Process p = pb.start();
        boolean termino = p.waitFor(10, TimeUnit.MINUTES);
        if (!termino || p.exitValue() != 0) {
            p.destroyForcibly();
            Files.deleteIfExists(sql);
            String detalle = Files.exists(errores) ? Files.readString(errores).trim() : "";
            throw new IOException("mysqldump " + (termino ? "terminó con error: " : "no terminó en 10 minutos. ")
                    + (detalle.isEmpty() ? "sin detalle" : detalle));
        }
        try (InputStream in = Files.newInputStream(sql);
             OutputStream out = new GZIPOutputStream(Files.newOutputStream(temporal))) {
            in.transferTo(out);
        } finally {
            Files.deleteIfExists(sql);
        }
        if (Files.size(temporal) < 200) {
            Files.deleteIfExists(temporal);
            throw new IOException("la copia salió vacía");
        }
        verificar(temporal);
        if (!claveCifrado.isEmpty()) {
            Path cifrada = carpeta.resolve(nombre + CifradoCopia.EXTENSION + ".parcial");
            try {
                CifradoCopia.cifrar(temporal, cifrada, claveCifrado);
                verificar(cifrada, claveCifrado);   // se comprueba que se pueda descifrar antes de darla por buena
            } finally {
                Files.deleteIfExists(temporal);
            }
            destino = carpeta.resolve(nombre + CifradoCopia.EXTENSION);
            temporal = cifrada;
        }
        Files.move(temporal, destino);
        Files.deleteIfExists(errores);
        return destino;
    }

    /**
     * Revisa que la copia se pueda leer completa y que sirva para restaurar:
     * que el comprimido no esté dañado, que tenga las tablas y que haya terminado bien.
     */
    static void verificar(Path copia) throws IOException {
        verificar(copia, "");
    }

    static void verificar(Path copia, String claveCifrado) throws IOException {
        boolean tablas = false;
        boolean completa = false;
        boolean cifrada = copia.getFileName().toString().contains(CifradoCopia.EXTENSION);
        if (cifrada && (claveCifrado == null || claveCifrado.isEmpty())) {
            throw new IOException("la copia está cifrada y no hay clave en app.backup.cifrado");
        }
        try (var lector = new java.io.BufferedReader(new java.io.InputStreamReader(
                new java.util.zip.GZIPInputStream(cifrada ? CifradoCopia.abrir(copia, claveCifrado) : Files.newInputStream(copia)),
                java.nio.charset.StandardCharsets.UTF_8))) {
            String linea;
            while ((linea = lector.readLine()) != null) {
                if (linea.startsWith("CREATE TABLE")) {
                    tablas = true;
                } else if (linea.contains("GTID_PURGED")) {
                    throw new IOException("la copia trae GTID_PURGED y no se podría restaurar");
                } else if (linea.startsWith("-- Dump completed")) {
                    completa = true;
                }
            }
        } catch (java.util.zip.ZipException e) {
            Files.deleteIfExists(copia);
            throw new IOException("la copia salió dañada: " + e.getMessage());
        }
        if (!tablas || !completa) {
            Files.deleteIfExists(copia);
            throw new IOException("la copia está incompleta (" + (tablas ? "no terminó" : "no tiene tablas") + ")");
        }
    }

    private Path ultimaCopia() {
        if (!Files.isDirectory(carpeta)) {
            return null;
        }
        try (Stream<Path> s = Files.list(carpeta)) {
            return s.filter(f -> f.getFileName().toString().startsWith(PREFIJO)
                            && (f.toString().endsWith(".sql.gz") || f.toString().endsWith(".sql.gz" + CifradoCopia.EXTENSION)))
                    .max(Path::compareTo).orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private void borrarAntiguas() throws IOException {
        String limite = PREFIJO + LocalDate.now().minusDays(dias);
        try (Stream<Path> s = Files.list(carpeta)) {
            for (Path f : s.toList()) {
                String n = f.getFileName().toString();
                if (n.startsWith(PREFIJO) && (n.endsWith(".sql.gz") || n.endsWith(".sql.gz" + CifradoCopia.EXTENSION))
                        && n.compareTo(limite) < 0) {
                    Files.deleteIfExists(f);
                    log.info("Copia antigua eliminada: {}", n);
                }
            }
        }
    }
}
