package com.healthbiomedic.remisiones;

import static org.junit.jupiter.api.Assertions.*;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import com.healthbiomedic.remisiones.model.Equipo;
import com.healthbiomedic.remisiones.repository.EquipoRepository;

/**
 * Pruebas de punta a punta: levantan la aplicación real (Tomcat + base en memoria) y la usan
 * como un navegador. No necesitan MySQL.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class FlujosPrincipalesTest {

    @LocalServerPort
    int puerto;

    @Autowired
    EquipoRepository equipos;

    /** Un "navegador" con sus propias cookies. */
    class Navegador {
        final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        final String ip;

        Navegador(String ip) {
            this.ip = ip;
        }

        HttpResponse<String> get(String ruta) throws Exception {
            return http.send(base(ruta).GET().build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<byte[]> getBytes(String ruta) throws Exception {
            return http.send(base(ruta).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        }

        /** Envía un formulario con el token anti-CSRF de la página indicada. */
        HttpResponse<String> post(String paginaDelFormulario, String ruta, Map<String, String> campos, String... cabeceras)
                throws Exception {
            Map<String, String> datos = new LinkedHashMap<>(campos);
            datos.put("_csrf", token(get(paginaDelFormulario).body()));
            String cuerpo = datos.entrySet().stream()
                    .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                    .collect(Collectors.joining("&"));
            HttpRequest.Builder b = base(ruta).header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(cuerpo));
            for (int i = 0; i < cabeceras.length; i += 2) {
                b.header(cabeceras[i], cabeceras[i + 1]);
            }
            return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> login(String usuario, String clave, String... cabeceras) throws Exception {
            return post("/login", "/login", Map.of("usuario", usuario, "contrasena", clave), cabeceras);
        }

        private HttpRequest.Builder base(String ruta) {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                    .header("Accept", "text/html");   // como un navegador
            if (ip != null) {
                b.header("CF-Connecting-IP", ip);   // como lo manda Cloudflare
            }
            return b;
        }
    }

    private static String token(String html) {
        Matcher m = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(html);
        assertTrue(m.find(), "la página debe traer el token anti-CSRF");
        return m.group(1);
    }

    private static String destino(HttpResponse<?> r) {
        return r.headers().firstValue("Location").orElse("");
    }

    @Test
    void entrarConClaveCorrectaEIncorrecta() throws Exception {
        Navegador n = new Navegador("198.51.100.1");
        HttpResponse<String> mal = n.login("admin", "equivocada");
        assertTrue(destino(mal).endsWith("/login"));
        assertTrue(n.get("/login").body().contains("Credenciales incorrectas"));

        HttpResponse<String> bien = n.login("admin", "ClaveDePrueba123");
        assertTrue(destino(bien).endsWith("/"), "el administrador entra al inicio: " + destino(bien));
        assertEquals(200, n.get("/alquileres").statusCode());
    }

    @Test
    void sinSesionNoSeVenPaginasInternasNiDocumentos() throws Exception {
        Navegador n = new Navegador("198.51.100.2");
        assertTrue(destino(n.get("/alquileres")).endsWith("/login"));
        assertTrue(destino(n.getBytes("/remision/1")).endsWith("/login"));
    }

    @Test
    void elBloqueoEsPorEquipoYNoSeSaltaConCabecerasFalsas() throws Exception {
        Navegador atacante = new Navegador("203.0.113.66");
        for (int i = 0; i < 5; i++) {
            // Cambiar X-Forwarded-For en cada intento no sirve: la IP sale de CF-Connecting-IP
            atacante.login("admin", "adivinando" + i, "X-Forwarded-For", "10.9.9." + i);
        }
        atacante.login("admin", "ClaveDePrueba123");
        assertTrue(atacante.get("/login").body().contains("Demasiados intentos fallidos desde este equipo"),
                "el equipo del atacante queda en espera aunque ahora ponga la clave correcta");

        Navegador duenio = new Navegador("192.0.2.10");
        assertTrue(destino(duenio.login("admin", "ClaveDePrueba123")).endsWith("/"),
                "el dueño sigue entrando desde su propio equipo");
    }

    @Test
    void crearAlquilerYDescargarSusPdf() throws Exception {
        Equipo e = equipos.findAll().get(0);
        e.setPrecioPorDia(50000.0);
        equipos.save(e);

        Navegador n = new Navegador("198.51.100.3");
        n.login("admin", "ClaveDePrueba123");
        LocalDate inicio = LocalDate.now().plusDays(40);
        HttpResponse<String> r = n.post("/alquileres", "/alquilar", Map.of(
                "equipoIds", String.valueOf(e.getId()),
                "clienteNombre", "Clinica de Prueba",
                "clinicaHospital", "Hospital de Prueba",
                "fechaInicio", inicio.toString(),
                "fechaFin", inicio.plusDays(2).toString()));
        Matcher m = Pattern.compile("/alquiler/(\\d+)/confirmacion").matcher(destino(r));
        assertTrue(m.find(), "debe ir a la confirmación: " + destino(r));
        String id = m.group(1);

        for (String doc : new String[] {"/remision/", "/factura/"}) {
            HttpResponse<byte[]> pdf = n.getBytes(doc + id);
            assertEquals(200, pdf.statusCode(), doc);
            assertEquals("%PDF", new String(pdf.body(), 0, 4, StandardCharsets.US_ASCII), doc);
        }

        // El mismo equipo en fechas que se cruzan se rechaza
        HttpResponse<String> cruce = n.post("/alquileres", "/alquilar", Map.of(
                "equipoIds", String.valueOf(e.getId()),
                "clienteNombre", "Otra Clinica",
                "clinicaHospital", "Otro Hospital",
                "fechaInicio", inicio.plusDays(1).toString(),
                "fechaFin", inicio.plusDays(3).toString()));
        assertFalse(destino(cruce).contains("/confirmacion"));
    }

    @Test
    void recuperarContrasenaResponde() throws Exception {
        Navegador n = new Navegador("198.51.100.4");
        HttpResponse<String> r = n.post("/recuperar", "/recuperar", Map.of("dato", "admin"));
        assertTrue(destino(r).endsWith("/login"));
        assertTrue(n.get("/login").body().contains("te enviamos un enlace"));
        assertTrue(destino(n.get("/recuperar/enlace-que-no-existe-123456")).endsWith("/recuperar"));
    }

    @Test
    void ningunaPaginaTieneScriptsPorDentro() throws Exception {
        Navegador n = new Navegador("198.51.100.6");
        java.util.List<String> paginas = new java.util.ArrayList<>(java.util.List.of("/login", "/recuperar", "/terminos", "/privacidad"));
        n.login("admin", "ClaveDePrueba123");
        paginas.addAll(java.util.List.of("/", "/alquileres", "/admin/inventario", "/admin/equipos", "/admin/clientes", "/admin/estudio", "/ayuda", "/admin/usuarios", "/admin/tablero",
                "/admin/historial"));
        for (String p : paginas) {
            String html = (java.util.List.of("/login", "/recuperar", "/terminos", "/privacidad").contains(p) ? new Navegador("198.51.100.7") : n).get(p).body();
            assertFalse(Pattern.compile("<script(?![^>]*\\ssrc=)[^>]*>").matcher(html).find(), p + " tiene un <script> sin src");
            assertFalse(Pattern.compile("\\son(click|change|submit|input|load)=").matcher(html).find(), p + " tiene un on...=");
        }
    }

    @Test
    void losFormulariosDeConsultaNoPonenElTokenEnLaDireccion() throws Exception {
        Navegador n = new Navegador("198.51.100.8");
        n.login("admin", "ClaveDePrueba123");
        String html = n.get("/admin/tablero").body();
        Matcher m = Pattern.compile("(?s)<form[^>]*method=\"get\"[^>]*>.*?</form>").matcher(html);
        assertTrue(m.find(), "el tablero tiene el formulario del mes");
        assertFalse(m.group().contains("_csrf"));
        assertTrue(n.get("/alquileres").body().contains("name=\"_csrf\""), "los formularios POST sí lo llevan");
    }

    @Test
    void losArchivosLlevanHuellaParaQueElNavegadorNoUseVersionesViejas() throws Exception {
        String html = new Navegador("198.51.100.9").get("/login").body();
        Matcher m = Pattern.compile("src=\"(/js/acceso-[0-9a-f]{32}\\.js)\"").matcher(html);
        assertTrue(m.find(), "acceso.js debe llevar la huella de su contenido");
        assertTrue(Pattern.compile("href=\"/css/app-[0-9a-f]{32}\\.css\"").matcher(html).find());
        assertEquals(200, new Navegador("198.51.100.9").get(m.group(1)).statusCode());
        assertFalse(html.contains("jsessionid"), "la sesión nunca va en la dirección");
    }

    @Test
    void losErroresSoloMuestranElNumero() throws Exception {
        Navegador n = new Navegador("198.51.100.5");
        n.login("admin", "ClaveDePrueba123");
        HttpResponse<String> r = n.get("/pagina-que-no-existe");
        assertEquals(404, r.statusCode());
        assertTrue(r.body().contains(">404<"), r.body());
        assertFalse(r.body().contains("Exception"));
    }
}
