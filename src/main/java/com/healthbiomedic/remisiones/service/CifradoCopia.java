package com.healthbiomedic.remisiones.service;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cifra las copias de seguridad con AES-256-GCM (la clave sale de app.backup.cifrado con PBKDF2).
 * Así, si alguien copia el archivo (OneDrive, una USB), no puede leer cédulas ni datos de clientes.
 *
 * Formato del archivo .enc:  "HBC1" + sal (16 bytes) + iv (12 bytes) + datos cifrados (gzip del .sql).
 *
 * Para RESTAURAR una copia cifrada (en PowerShell, con la clave en la variable HB_CLAVE_COPIAS):
 *   $env:HB_CLAVE_COPIAS = "la clave de app.backup.cifrado"
 *   java -cp health-biomedic.jar "-Dloader.main=com.healthbiomedic.remisiones.service.CifradoCopia"
 *        org.springframework.boot.loader.launch.PropertiesLauncher  copia.sql.gz.enc  copia.sql.gz
 * y luego descomprimir el .gz y ejecutar  mysql -u root healthbiomedic < copia.sql
 */
public final class CifradoCopia {

    static final String EXTENSION = ".enc";
    private static final byte[] MAGIA = "HBC1".getBytes(StandardCharsets.US_ASCII);
    private static final int ITERACIONES = 210_000;
    private static final SecureRandom AZAR = new SecureRandom();

    private CifradoCopia() { }

    private static Cipher cifrador(int modo, String clave, byte[] sal, byte[] iv) throws IOException {
        try {
            SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] llave = f.generateSecret(new PBEKeySpec(clave.toCharArray(), sal, ITERACIONES, 256)).getEncoded();
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(modo, new SecretKeySpec(llave, "AES"), new GCMParameterSpec(128, iv));
            Arrays.fill(llave, (byte) 0);
            return c;
        } catch (GeneralSecurityException e) {
            throw new IOException("no se pudo preparar el cifrado: " + e.getMessage(), e);
        }
    }

    /** Cifra origen en destino. */
    public static void cifrar(Path origen, Path destino, String clave) throws IOException {
        byte[] sal = new byte[16];
        byte[] iv = new byte[12];
        AZAR.nextBytes(sal);
        AZAR.nextBytes(iv);
        Cipher c = cifrador(Cipher.ENCRYPT_MODE, clave, sal, iv);
        try (InputStream in = Files.newInputStream(origen); OutputStream out = Files.newOutputStream(destino)) {
            out.write(MAGIA);
            out.write(sal);
            out.write(iv);
            try (OutputStream co = new CipherOutputStream(out, c)) {
                in.transferTo(co);
            }
        }
    }

    /** Abre una copia cifrada y devuelve los datos ya descifrados (el gzip). Falla si la clave no es la correcta. */
    public static InputStream abrir(Path cifrada, String clave) throws IOException {
        DataInputStream in = new DataInputStream(Files.newInputStream(cifrada));
        try {
            byte[] magia = new byte[4];
            byte[] sal = new byte[16];
            byte[] iv = new byte[12];
            in.readFully(magia);
            if (!Arrays.equals(magia, MAGIA)) {
                throw new IOException("el archivo no es una copia cifrada de Health Biomedic");
            }
            in.readFully(sal);
            in.readFully(iv);
            return new CipherInputStream(in, cifrador(Cipher.DECRYPT_MODE, clave, sal, iv));
        } catch (IOException e) {
            in.close();
            throw e;
        }
    }

    /** Descifra una copia desde la consola. La clave se toma de la variable de entorno HB_CLAVE_COPIAS. */
    public static void main(String[] args) throws IOException {
        String clave = System.getenv("HB_CLAVE_COPIAS");
        if (args.length != 2 || clave == null || clave.isBlank()) {
            System.err.println("Uso: define HB_CLAVE_COPIAS y pasa <copia.sql.gz.enc> <salida.sql.gz>");
            System.exit(2);
        }
        try (InputStream in = abrir(Path.of(args[0]), clave); OutputStream out = Files.newOutputStream(Path.of(args[1]))) {
            in.transferTo(out);
        }
        System.out.println("Listo: " + args[1]);
    }
}
