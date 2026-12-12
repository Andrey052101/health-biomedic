package com.healthbiomedic.remisiones.service;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** La app revisa cada copia de seguridad antes de darla por buena. */
class VerificarCopiaTest {

    @TempDir
    Path carpeta;

    private Path copia(String contenido) throws IOException {
        Path f = carpeta.resolve("copia.sql.gz");
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(f))) {
            out.write(contenido.getBytes(StandardCharsets.UTF_8));
        }
        return f;
    }

    @Test
    void aceptaUnaCopiaCompleta() throws IOException {
        CopiaSeguridadService.verificar(copia("""
                CREATE TABLE `usuarios` (id bigint);
                INSERT INTO `usuarios` VALUES (1);
                -- Dump completed on 2026-12-11
                """));
    }

    @Test
    void rechazaUnaCopiaQueNoSePodriaRestaurar() throws IOException {
        Path f = copia("""
                SET @@GLOBAL.GTID_PURGED=/*!80000 '+'*/ 'abc:1-5';
                CREATE TABLE `usuarios` (id bigint);
                -- Dump completed on 2026-12-11
                """);
        IOException e = assertThrows(IOException.class, () -> CopiaSeguridadService.verificar(f));
        assertTrue(e.getMessage().contains("GTID"));
    }

    @Test
    void rechazaUnaCopiaCortadaODanada() throws IOException {
        assertThrows(IOException.class, () -> CopiaSeguridadService.verificar(copia("CREATE TABLE `x` (id int);\n")));
        Path rota = carpeta.resolve("rota.sql.gz");
        Files.write(rota, new byte[] {0x1f, (byte) 0x8b, 1, 2, 3});
        assertThrows(IOException.class, () -> CopiaSeguridadService.verificar(rota));
    }
}
