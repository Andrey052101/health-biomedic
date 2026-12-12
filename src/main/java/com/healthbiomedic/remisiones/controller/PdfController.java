package com.healthbiomedic.remisiones.controller;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.AlquilerItem;
import com.healthbiomedic.remisiones.model.Equipo;
import com.healthbiomedic.remisiones.model.Factura;
import com.healthbiomedic.remisiones.model.Remision;
import com.healthbiomedic.remisiones.service.AlquilerService;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;

import jakarta.servlet.http.HttpSession;

/**
 * Genera la remisión y la factura en PDF, con el formato del Excel
 * "Remision_Equipos_Medicos" y los colores del manual de identidad.
 *   /remision/{id}                      -> se abre en el navegador (ver / imprimir)
 *   /remision/{id}?descargar=true       -> se descarga el archivo
 * Lo mismo para /factura/{id}.
 * Si el alquiler tiene varios equipos, cada uno sale en su propia fila.
 */
@Controller
public class PdfController {

    // Colores oficiales (manual de identidad Health Biomedic)
    private static final Color HB_OSCURO = new Color(0, 56, 23);     // #003817
    private static final Color HB_MEDIO = new Color(2, 104, 66);     // #026842
    private static final Color HB_VERDE = new Color(0, 157, 113);    // #009D71
    private static final Color HB_MENTA = new Color(230, 255, 247);  // fondo suave derivado de #98FFE0

    private static final Color GRIS = new Color(242, 242, 242);       // como el Excel (#F2F2F2)
    private static final Color BORDE = new Color(196, 222, 211);
    private static final Color TEXTO = new Color(31, 31, 31);
    private static final Color TEXTO_SUAVE = new Color(89, 89, 89);

    private static final String LOGO = "static/img/logo_health_biomedic.png";
    private static final String PREFIJO_REF = "HB-";

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Font fNormal = new Font(Font.HELVETICA, 9, Font.NORMAL, TEXTO);
    private final Font fNegrita = new Font(Font.HELVETICA, 9, Font.BOLD, TEXTO);
    private final Font fEtiqueta = new Font(Font.HELVETICA, 9, Font.BOLD, Color.WHITE);
    private final Font fTh = new Font(Font.HELVETICA, 8.5f, Font.BOLD, Color.WHITE);
    private final Font fContenido = new Font(Font.HELVETICA, 7.5f, Font.NORMAL, TEXTO_SUAVE);
    private final Font fItem = new Font(Font.HELVETICA, 9, Font.BOLD, HB_OSCURO);
    private final Font fPeq = new Font(Font.HELVETICA, 8, Font.NORMAL, TEXTO_SUAVE);
    private final Font fTotal = new Font(Font.HELVETICA, 10, Font.BOLD, Color.WHITE);
    private final Font fRef = new Font(Font.HELVETICA, 7.5f, Font.BOLD, HB_MEDIO);

    @Value("${empresa.nombre:HEALTH BIOMEDIC S.A.S.}")
    private String empNombre;

    @Value("${empresa.nit:}")
    private String empNit;

    @Value("${empresa.direccion:Carrera 90 #6A-47, Bogotá D.C.}")
    private String empDireccion;

    @Value("${empresa.telefono:318 876 3548}")
    private String empTelefono;

    @Value("${empresa.email:healthbiomedicsas@gmail.com}")
    private String empEmail;

    @Value("${empresa.titulo-factura:CUENTA DE COBRO}")
    private String tituloFactura;

    @Value("${empresa.ciudad:Bogotá D.C.}")
    private String empCiudad;

    @Value("${empresa.banco:}")
    private String banco;

    @Value("${empresa.cuenta-tipo:}")
    private String cuentaTipo;

    @Value("${empresa.cuenta-numero:}")
    private String cuentaNumero;

    @Value("${empresa.cuenta-titular:}")
    private String cuentaTitular;

    @Autowired
    private AlquilerService service;

    // ---------------------------------------------------------------- endpoints

    @GetMapping("/remision/{id}")
    public ResponseEntity<byte[]> remision(@PathVariable Long id,
                                           @RequestParam(defaultValue = "false") boolean descargar,
                                           HttpSession s) throws Exception {

        Alquiler a = service.buscarAlquiler(id);
        if (a == null) {
            return ResponseEntity.notFound().build();
        }
        if (!service.puedeVer(a, (String) s.getAttribute("rol"), (Long) s.getAttribute("usuarioId"))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Remision r = service.buscarRemision(id);
        if (r == null) {
            return ResponseEntity.notFound().build();
        }

        return respuesta(remisionPdf(a, r, service.buscarFactura(id)), r.getCodigoRemision(), descargar);
    }

    @GetMapping("/factura/{id}")
    public ResponseEntity<byte[]> factura(@PathVariable Long id,
                                          @RequestParam(defaultValue = "false") boolean descargar,
                                          HttpSession s) throws Exception {

        Alquiler a = service.buscarAlquiler(id);
        if (a == null) {
            return ResponseEntity.notFound().build();
        }
        if (!service.puedeVer(a, (String) s.getAttribute("rol"), (Long) s.getAttribute("usuarioId"))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Factura f = service.buscarFactura(id);
        if (f == null) {
            return ResponseEntity.notFound().build();
        }

        return respuesta(facturaPdf(a, f, service.buscarRemision(id)), f.getNumeroCobro(), descargar);
    }

    private ResponseEntity<byte[]> respuesta(byte[] pdf, String nombre, boolean descargar) {
        String modo = descargar ? "attachment" : "inline";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, modo + "; filename=\"" + nombre + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    // ---------------------------------------------------------------- remisión

    private byte[] remisionPdf(Alquiler a, Remision r, Factura f) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = abrir(out, "Remisión " + r.getCodigoRemision());

        encabezado(doc, "REMISIÓN DE EQUIPOS MÉDICOS");

        datos(doc, new String[][]{
                {"No. Remisión", r.getCodigoRemision(), "Cliente", a.getClienteNombre()},
                {"Fecha", fecha(r.getFecha()), "Doctor", vacioSiNulo(a.getDoctorNombre())},
                {"Clínica", a.getClinicaHospital(), "Paciente", vacioSiNulo(a.getPaciente())},
                {"Período", fecha(a.getFechaInicio()) + " al " + fecha(a.getFechaFin())
                        + "  (" + a.getDias() + " " + (a.getDias() == 1 ? "día" : "días") + ")",
                        "Cédula", vacioSiNulo(a.getCedulaPaciente())}
        });

        doc.add(barra("EQUIPOS DESPACHADOS", 12));

        long dias = (f != null && f.getDias() != null) ? f.getDias() : a.getDias();
        PdfPTable t = tablaEquipos(a, dias, true);

        double subtotal = (f != null && f.getSubtotal() != null) ? f.getSubtotal() : calcularSubtotal(a, dias);
        double iva = (f != null && f.getImpuestos() != null) ? f.getImpuestos() : subtotal * 0.19;
        double total = (f != null && f.getTotalPagar() != null) ? f.getTotalPagar() : subtotal + iva;
        filasTotales(t, 7, 5, subtotal, iva, total, "TOTAL");
        doc.add(t);

        doc.add(barra("NOTAS", 12));
        PdfPCell notas = new PdfPCell(new Phrase(nvl(r.getObservaciones()), fNormal));
        notas.setBorderColor(BORDE);
        notas.setPadding(8);
        notas.setMinimumHeight(52);
        PdfPTable tn = new PdfPTable(1);
        tn.setWidthPercentage(100);
        tn.addCell(notas);
        doc.add(tn);

        Paragraph condiciones = new Paragraph(
                "El cliente declara recibir los equipos descritos en perfecto estado operativo y se compromete "
                        + "a devolverlos en la fecha acordada y en las mismas condiciones en que fueron entregados. "
                        + "Cualquier novedad debe reportarse al soporte técnico de "
                        + (empNombre.endsWith(".") ? empNombre : empNombre + "."),
                fPeq);
        condiciones.setSpacingBefore(8);
        doc.add(condiciones);

        firmas(doc);

        doc.close();
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- cuenta de cobro

    private static final DateTimeFormatter FECHA_LARGA =
            DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-CO"));

    /**
     * Cuenta de cobro (no es factura electrónica de venta).
     * Lleva: ciudad y fecha, "debe a", valor en letras, detalle con IVA, datos para consignar y firma.
     */
    private byte[] facturaPdf(Alquiler a, Factura f, Remision r) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String numero = f.getNumeroCobro();
        Document doc = abrir(out, tituloFactura + " " + numero);

        encabezado(doc, tituloFactura.toUpperCase(Locale.forLanguageTag("es-CO")));

        datos(doc, new String[][]{
                {"No.", numero, "Cliente", a.getClienteNombre()},
                {"Fecha", fecha(f.getFecha()), "Clínica", a.getClinicaHospital()},
                {"Doctor", vacioSiNulo(a.getDoctorNombre()), "Paciente", vacioSiNulo(a.getPaciente())},
                {"Remisión", r != null ? r.getCodigoRemision() : "-", "Período",
                        fecha(a.getFechaInicio()) + " al " + fecha(a.getFechaFin())}
        });

        double total = f.getTotalPagar() == null ? 0 : f.getTotalPagar();

        // "Debe a ... la suma de ..."
        Paragraph lugar = new Paragraph(empCiudad + ", " + (f.getFecha() == null ? "" : f.getFecha().format(FECHA_LARGA)), fNormal);
        lugar.setSpacingBefore(12);
        doc.add(lugar);

        PdfPTable debe = new PdfPTable(new float[]{1.25f, 5.75f});
        debe.setWidthPercentage(100);
        debe.setSpacingBefore(6);
        debe.addCell(etiqueta("DEBE A"));
        debe.addCell(valor(empNombre + (empNit.isBlank() ? "" : "   —   NIT " + empNit)));
        debe.addCell(etiqueta("LA SUMA DE"));
        PdfPCell suma = valor("");
        suma.setPhrase(new Phrase(NumeroEnLetras.pesos(total) + "   (" + dinero(total) + ")", fNegrita));
        debe.addCell(suma);
        debe.addCell(etiqueta("CONCEPTO"));
        debe.addCell(valor("Alquiler de equipos médicos del " + fecha(a.getFechaInicio()) + " al "
                + fecha(a.getFechaFin()) + " (" + a.getDias() + (a.getDias() == 1 ? " día" : " días") + "), según detalle."));
        doc.add(debe);

        doc.add(barra("DETALLE DEL SERVICIO", 12));

        long dias = f.getDias() == null ? a.getDias() : f.getDias();
        PdfPTable t = tablaEquipos(a, dias, false);
        filasTotales(t, 7, 5,
                f.getSubtotal() == null ? 0 : f.getSubtotal(),
                f.getImpuestos() == null ? 0 : f.getImpuestos(),
                total,
                "TOTAL A PAGAR");
        doc.add(t);

        // Datos para consignar
        doc.add(barra("DATOS PARA EL PAGO", 12));
        PdfPTable pago = new PdfPTable(new float[]{1.25f, 2.2f, 1.15f, 2.4f});
        pago.setWidthPercentage(100);
        pago.addCell(etiqueta("Banco"));
        pago.addCell(valor(banco));
        pago.addCell(etiqueta("Tipo de cuenta"));
        pago.addCell(valor(cuentaTipo));
        pago.addCell(etiqueta("No. de cuenta"));
        pago.addCell(valor(cuentaNumero));
        pago.addCell(etiqueta("Titular"));
        pago.addCell(valor(cuentaTitular.isBlank() ? empNombre : cuentaTitular));
        doc.add(pago);

        Paragraph nota = new Paragraph(
                "Este documento es una cuenta de cobro y no constituye factura electrónica de venta. "
                        + "Valores en pesos colombianos (COP); tarifa por día, incluye IVA del 19 %."
                        + (r != null ? " Remisión asociada: " + r.getCodigoRemision() + "." : ""),
                fPeq);
        nota.setSpacingBefore(10);
        doc.add(nota);

        // Firma de quien cobra
        PdfPTable firma = new PdfPTable(new float[]{1.2f, 1f});
        firma.setWidthPercentage(100);
        firma.setSpacingBefore(44);
        PdfPCell f1 = firma("Firma autorizada\n" + empNombre + (empNit.isBlank() ? "" : "  ·  NIT " + empNit));
        firma.addCell(f1);
        firma.addCell(vacia(1));
        doc.add(firma);

        doc.close();
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- tabla de equipos (igual al Excel)

    /**
     * Columnas: Ítem | Equipo | Contenido / Accesorios | Días | Valor / día | Total | REF.
     * En la remisión el contenido sale completo; en la factura, en letra pequeña bajo el nombre.
     */
    private PdfPTable tablaEquipos(Alquiler a, long dias, boolean remision) throws DocumentException {
        PdfPTable t = new PdfPTable(new float[]{0.72f, 2.2f, 3.05f, 0.75f, 1.45f, 1.78f, 1.2f});
        t.setWidthPercentage(100);
        t.setHeaderRows(1);
        for (String h : new String[]{"Ítem", "Equipo", "Contenido / Accesorios", "Días",
                "Valor / día", "Total", "REF"}) {
            t.addCell(th(h));
        }

        int n = 1;
        for (AlquilerItem item : a.getItems()) {
            Equipo e = item.getEquipo();
            double valorDia = item.getValorDia() == null ? 0 : item.getValorDia();
            Color fondo = (n % 2 == 0) ? GRIS : Color.WHITE;

            t.addCell(celda(new Phrase(String.valueOf(n++), fItem), Element.ALIGN_CENTER, fondo));
            t.addCell(celda(new Phrase(e.getNombre(), fNegrita), Element.ALIGN_LEFT, fondo));

            String contenido = nvl(e.getDescripcion());
            if (!remision && e.getInvima() != null && !e.getInvima().isBlank()
                    && !e.getInvima().startsWith("POR-REGISTRAR")) {
                contenido += "\nINVIMA: " + e.getInvima();
            }
            t.addCell(celda(new Phrase(contenido, fContenido), Element.ALIGN_LEFT, fondo));

            t.addCell(celda(new Phrase(String.valueOf(dias), fNormal), Element.ALIGN_CENTER, fondo));
            t.addCell(celda(new Phrase(dinero(valorDia), fNormal), Element.ALIGN_RIGHT, fondo));
            t.addCell(celda(new Phrase(dinero(valorDia * dias), fNegrita), Element.ALIGN_RIGHT, fondo));
            t.addCell(celda(new Phrase(referencia(e), fRef), Element.ALIGN_CENTER, fondo));
        }
        return t;
    }

    /** SUBTOTAL / IVA / TOTAL dentro de la misma tabla, como en el Excel. */
    private void filasTotales(PdfPTable t, int columnas, int colsEtiqueta,
                              double subtotal, double iva, double total, String textoTotal) {
        int resto = columnas - colsEtiqueta - 1;

        t.addCell(etiquetaTotal("SUBTOTAL", colsEtiqueta, HB_VERDE));
        t.addCell(celda(new Phrase(dinero(subtotal), fNegrita), Element.ALIGN_RIGHT, GRIS));
        t.addCell(vacia(resto));

        t.addCell(etiquetaTotal("IVA (19 %)", colsEtiqueta, HB_VERDE));
        t.addCell(celda(new Phrase(dinero(iva), fNormal), Element.ALIGN_RIGHT, Color.WHITE));
        t.addCell(vacia(resto));

        t.addCell(etiquetaTotal(textoTotal, colsEtiqueta, HB_OSCURO));
        PdfPCell vt = new PdfPCell(new Phrase(dinero(total), fTotal));
        vt.setBackgroundColor(HB_OSCURO);
        vt.setBorderColor(HB_OSCURO);
        vt.setPadding(6);
        vt.setHorizontalAlignment(Element.ALIGN_RIGHT);
        t.addCell(vt);
        t.addCell(vacia(resto));
    }

    private double calcularSubtotal(Alquiler a, long dias) {
        return a.getItems().stream()
                .mapToDouble(i -> i.getValorDia() == null ? 0 : i.getValorDia())
                .sum() * dias;
    }

    /** "HB-1ASP" -> "1ASP" (la REF del Excel). */
    private String referencia(Equipo e) {
        String s = e.getCodigoSerial();
        if (s == null || s.isBlank()) {
            return "-";
        }
        return s.startsWith(PREFIJO_REF) ? s.substring(PREFIJO_REF.length()) : s;
    }

    // ---------------------------------------------------------------- piezas comunes

    private Document abrir(ByteArrayOutputStream out, String tituloDocumento) throws DocumentException {
        Document doc = new Document(PageSize.A4, 36, 36, 30, 56);
        PdfWriter writer = PdfWriter.getInstance(doc, out);
        writer.setPageEvent(new Pie());
        doc.addTitle(tituloDocumento);
        doc.addAuthor(empNombre);
        doc.open();
        return doc;
    }

    /** Logo + datos de la empresa y, debajo, la barra verde con el título (como el Excel). */
    private void encabezado(Document doc, String titulo) throws Exception {
        PdfPTable cab = new PdfPTable(new float[]{1.25f, 1.75f});
        cab.setWidthPercentage(100);

        PdfPCell izq = new PdfPCell();
        izq.setBorder(Rectangle.NO_BORDER);
        izq.setPaddingBottom(6);
        izq.setVerticalAlignment(Element.ALIGN_MIDDLE);
        ClassPathResource logoRes = new ClassPathResource(LOGO);
        if (logoRes.exists()) {
            Image logo = Image.getInstance(logoRes.getURL());
            logo.scaleToFit(200, 74);
            izq.addElement(logo);
        } else {
            izq.addElement(new Paragraph("HEALTH BIOMEDIC", new Font(Font.HELVETICA, 16, Font.BOLD, HB_OSCURO)));
        }
        cab.addCell(izq);

        PdfPCell der = new PdfPCell();
        der.setBorder(Rectangle.NO_BORDER);
        der.setVerticalAlignment(Element.ALIGN_MIDDLE);
        der.addElement(derecha(empNombre, new Font(Font.HELVETICA, 12, Font.BOLD, HB_OSCURO)));
        if (!empNit.isBlank()) {
            der.addElement(derecha("NIT: " + empNit, new Font(Font.HELVETICA, 9, Font.BOLD, HB_MEDIO)));
        }
        der.addElement(derecha(empDireccion, fPeq));
        der.addElement(derecha("Tel: " + empTelefono + "   |   " + empEmail, fPeq));
        cab.addCell(der);

        doc.add(cab);

        // Línea fina de marca + barra del título
        PdfPTable linea = new PdfPTable(1);
        linea.setWidthPercentage(100);
        linea.setSpacingBefore(4);
        PdfPCell l = new PdfPCell();
        l.setFixedHeight(3);
        l.setBorder(Rectangle.NO_BORDER);
        l.setBackgroundColor(HB_MEDIO);
        linea.addCell(l);
        doc.add(linea);

        doc.add(barra(titulo, 0));
    }

    /** Cuadro de datos en 4 columnas: etiqueta verde | valor | etiqueta verde | valor. */
    private void datos(Document doc, String[][] filas) throws DocumentException {
        PdfPTable t = new PdfPTable(new float[]{1.25f, 2.2f, 1.15f, 2.4f});
        t.setWidthPercentage(100);
        t.setSpacingBefore(8);
        for (String[] f : filas) {
            t.addCell(etiqueta(f[0]));
            t.addCell(valor(f[1]));
            t.addCell(etiqueta(f[2]));
            t.addCell(valor(f[3]));
        }
        doc.add(t);
    }

    /** Barra verde a todo el ancho con texto blanco centrado. */
    private PdfPTable barra(String texto, float espacioAntes) {
        PdfPTable t = new PdfPTable(1);
        t.setWidthPercentage(100);
        t.setSpacingBefore(espacioAntes);
        PdfPCell c = new PdfPCell(new Phrase(texto, new Font(Font.HELVETICA, 11, Font.BOLD, Color.WHITE)));
        c.setBackgroundColor(HB_VERDE);
        c.setBorderColor(HB_VERDE);
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        c.setPaddingTop(5);
        c.setPaddingBottom(7);
        t.addCell(c);
        return t;
    }

    private void firmas(Document doc) throws DocumentException {
        PdfPTable t = new PdfPTable(new float[]{1f, 0.25f, 1f});
        t.setWidthPercentage(100);
        t.setSpacingBefore(48);
        t.addCell(firma("Entrega (Nombre, cargo y firma)"));
        t.addCell(vacia(1));
        t.addCell(firma("Recibe (Nombre, cargo y firma)"));
        doc.add(t);
    }

    private PdfPCell firma(String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fPeq));
        c.setBorder(Rectangle.TOP);
        c.setBorderColor(HB_OSCURO);
        c.setBorderWidthTop(0.8f);
        c.setPaddingTop(5);
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        return c;
    }

    private Paragraph derecha(String texto, Font fuente) {
        Paragraph p = new Paragraph(texto, fuente);
        p.setAlignment(Element.ALIGN_RIGHT);
        return p;
    }

    private PdfPCell etiqueta(String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fEtiqueta));
        c.setBackgroundColor(HB_VERDE);
        c.setBorderColor(Color.WHITE);
        c.setPadding(5);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private PdfPCell valor(String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto == null ? "" : texto, fNormal));
        c.setBorderColor(BORDE);
        c.setBackgroundColor(HB_MENTA);
        c.setPadding(5);
        c.setMinimumHeight(20);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private PdfPCell etiquetaTotal(String texto, int colspan, Color fondo) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fEtiqueta));
        c.setColspan(colspan);
        c.setBackgroundColor(fondo);
        c.setBorderColor(fondo);
        c.setPadding(6);
        c.setHorizontalAlignment(Element.ALIGN_RIGHT);
        return c;
    }

    private PdfPCell vacia(int colspan) {
        PdfPCell c = new PdfPCell();
        c.setColspan(colspan);
        c.setBorder(Rectangle.NO_BORDER);
        return c;
    }

    private PdfPCell th(String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fTh));
        c.setBackgroundColor(HB_VERDE);
        c.setBorderColor(Color.WHITE);
        c.setPadding(6);
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private PdfPCell celda(Phrase contenido, int alineacion, Color fondo) {
        PdfPCell c = new PdfPCell(contenido);
        c.setBorderColor(BORDE);
        c.setBackgroundColor(fondo);
        c.setPadding(5);
        c.setHorizontalAlignment(alineacion);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private String fecha(LocalDate d) {
        return d == null ? "-" : d.format(FECHA);
    }

    private String dinero(Double v) {
        return String.format(Locale.forLanguageTag("es-CO"), "$ %,.0f", v == null ? 0.0 : v);
    }

    private String vacioSiNulo(String s) {
        return s == null ? "" : s;
    }

    private String nvl(String s) {
        return (s == null || s.isBlank()) ? "-" : s;
    }

    /** Pie de página con el slogan y los datos de la empresa en todas las hojas. */
    private class Pie extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            float centro = (document.right() + document.left()) / 2;
            ColumnText.showTextAligned(
                    writer.getDirectContent(), Element.ALIGN_CENTER,
                    new Phrase("CALIDAD DE SERVICIO, CALIDAD DE VIDA",
                            new Font(Font.HELVETICA, 7.5f, Font.BOLD, HB_MEDIO)),
                    centro, document.bottom() - 18, 0);
            String texto = empNombre
                    + (empNit.isBlank() ? "" : " | NIT " + empNit)
                    + " | " + empDireccion
                    + " | Tel. " + empTelefono
                    + " | " + empEmail;
            ColumnText.showTextAligned(
                    writer.getDirectContent(), Element.ALIGN_CENTER,
                    new Phrase(texto, fPeq),
                    centro, document.bottom() - 30, 0);
        }
    }
}
