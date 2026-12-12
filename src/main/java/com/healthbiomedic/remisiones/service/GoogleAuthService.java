package com.healthbiomedic.remisiones.service;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.databind.json.JsonMapper;

/**
 * Verifica el "ID token" que entrega el botón "Continuar con Google".
 *
 * El token es un JWT firmado por Google. Aquí se comprueba, sin librerías extra:
 *  - la firma RS256 con las llaves públicas de Google (se guardan en memoria 1 hora),
 *  - que lo emitió Google (iss), que es para ESTA app (aud = nuestro Client ID),
 *  - que no ha vencido (exp) y que el correo está verificado por Google.
 *
 * Si google.client-id está vacío, el ingreso con Google queda apagado y el botón no aparece.
 */
@Service
public class GoogleAuthService {

    private static final Logger log = LoggerFactory.getLogger(GoogleAuthService.class);
    private static final String LLAVES_URL = "https://www.googleapis.com/oauth2/v3/certs";
    private static final Set<String> EMISORES = Set.of("accounts.google.com", "https://accounts.google.com");

    /** Datos de la persona que se obtienen del token ya verificado. */
    public record PerfilGoogle(String id, String email, String nombre) { }

    private final String clientId;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private volatile Map<String, PublicKey> llaves = Map.of();
    private volatile Instant llavesVencen = Instant.EPOCH;

    public GoogleAuthService(@Value("${google.client-id:}") String clientId) {
        this.clientId = clientId == null ? "" : clientId.trim();
    }

    public boolean activo() {
        return !clientId.isEmpty();
    }

    public String getClientId() {
        return clientId;
    }

    /** Devuelve el perfil si el token es válido; lanza IllegalArgumentException si no lo es. */
    @SuppressWarnings("unchecked")
    public PerfilGoogle verificar(String credencial) {
        if (!activo()) {
            throw new IllegalArgumentException("El ingreso con Google no está configurado.");
        }
        if (credencial == null || credencial.length() > 4096) {
            throw new IllegalArgumentException("Respuesta de Google no válida.");
        }
        String[] partes = credencial.split("\\.");
        if (partes.length != 3) {
            throw new IllegalArgumentException("Respuesta de Google no válida.");
        }
        try {
            Base64.Decoder b64 = Base64.getUrlDecoder();
            Map<String, Object> cabecera = json.readValue(new String(b64.decode(partes[0]), StandardCharsets.UTF_8), Map.class);
            Map<String, Object> datos = json.readValue(new String(b64.decode(partes[1]), StandardCharsets.UTF_8), Map.class);

            if (!"RS256".equals(cabecera.get("alg"))) {
                throw new IllegalArgumentException("Firma de Google no válida.");
            }
            PublicKey llave = llave(String.valueOf(cabecera.get("kid")));
            Signature firma = Signature.getInstance("SHA256withRSA");
            firma.initVerify(llave);
            firma.update((partes[0] + "." + partes[1]).getBytes(StandardCharsets.US_ASCII));
            if (!firma.verify(b64.decode(partes[2]))) {
                throw new IllegalArgumentException("Firma de Google no válida.");
            }

            if (!EMISORES.contains(String.valueOf(datos.get("iss")))) {
                throw new IllegalArgumentException("El token no lo emitió Google.");
            }
            Object aud = datos.get("aud");
            boolean paraNosotros = aud instanceof List<?> l ? l.contains(clientId) : clientId.equals(aud);
            if (!paraNosotros) {
                throw new IllegalArgumentException("El token no es para esta aplicación.");
            }
            long exp = Long.parseLong(String.valueOf(datos.get("exp")));
            if (Instant.now().getEpochSecond() > exp + 60) {
                throw new IllegalArgumentException("El inicio de sesión con Google venció. Intenta de nuevo.");
            }
            String email = datos.get("email") == null ? null : String.valueOf(datos.get("email")).trim().toLowerCase();
            boolean verificado = Boolean.TRUE.equals(datos.get("email_verified"))
                    || "true".equals(String.valueOf(datos.get("email_verified")));
            if (email == null || email.isBlank() || !verificado) {
                throw new IllegalArgumentException("Tu correo de Google no está verificado.");
            }
            String nombre = datos.get("name") == null ? email : String.valueOf(datos.get("name")).trim();
            return new PerfilGoogle(String.valueOf(datos.get("sub")), email, nombre);

        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.warn("No se pudo verificar el token de Google: {}", e.toString());
            throw new IllegalArgumentException("No se pudo verificar tu cuenta de Google. Intenta de nuevo.");
        }
    }

    /** Busca la llave pública por su "kid"; si no está, vuelve a descargar las llaves de Google. */
    private PublicKey llave(String kid) throws Exception {
        PublicKey k = Instant.now().isBefore(llavesVencen) ? llaves.get(kid) : null;
        if (k == null) {
            descargarLlaves();
            k = llaves.get(kid);
        }
        if (k == null) {
            throw new IllegalArgumentException("Firma de Google no válida.");
        }
        return k;
    }

    @SuppressWarnings("unchecked")
    private synchronized void descargarLlaves() throws Exception {
        HttpResponse<String> r = http.send(
                HttpRequest.newBuilder(URI.create(LLAVES_URL)).timeout(Duration.ofSeconds(8)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) {
            throw new IllegalStateException("Google respondió " + r.statusCode());
        }
        Map<String, Object> jwks = json.readValue(r.body(), Map.class);
        Map<String, PublicKey> nuevas = new HashMap<>();
        KeyFactory kf = KeyFactory.getInstance("RSA");
        for (Object o : (List<Object>) jwks.get("keys")) {
            Map<String, Object> jwk = (Map<String, Object>) o;
            if (!"RSA".equals(jwk.get("kty"))) {
                continue;
            }
            BigInteger n = new BigInteger(1, Base64.getUrlDecoder().decode(String.valueOf(jwk.get("n"))));
            BigInteger e = new BigInteger(1, Base64.getUrlDecoder().decode(String.valueOf(jwk.get("e"))));
            nuevas.put(String.valueOf(jwk.get("kid")), kf.generatePublic(new RSAPublicKeySpec(n, e)));
        }
        llaves = Map.copyOf(nuevas);
        llavesVencen = Instant.now().plus(Duration.ofHours(1));
    }
}
