package com.healthbiomedic.remisiones.controller;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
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
import com.lowagie.text.Chunk;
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
 * Genera la remisión y la factura en PDF.
 *   /remision/{id}                      -> se abre en el navegador (ver / imprimir)
 *   /remision/{id}?descargar=true       -> se descarga el archivo
 * Lo mismo para /factura/{id}.
 * Si el alquiler tiene varios equipos, cada uno sale en su propia fila.
 */
@Controller
public class PdfController {

    private static final Color AZUL = new Color(11, 30, 56);
    private static final Color VERDE = new Color(34, 160, 90);
    private static final Color GRIS = new Color(243, 244, 246);
    private static final Color BORDE = new Color(209, 213, 219);
    private static final Color TEXTO_SUAVE = new Color(107, 114, 128);

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Font fNormal = new Font(Font.HELVETICA, 10);
    private final Font fNegrita = new Font(Font.HELVETICA, 10, Font.BOLD);
    private final Font fSeccion = new Font(Font.HELVETICA, 10, Font.BOLD, VERDE);
    private final Font fTh = new Font(Font.HELVETICA, 9, Font.BOLD, Color.WHITE);
    private final Font fPeq = new Font(Font.HELVETICA, 8, Font.NORMAL, TEXTO_SUAVE);
    private final Font fTotal = new Font(Font.HELVETICA, 11, Font.BOLD, Color.WHITE);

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

    @Value("${empresa.titulo-factura:FACTURA DE ALQUILER}")
    private String tituloFactura;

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
        if (!service.puedeVer(a, (String) s.getAttribute("rol"), (String) s.getAttribute("usuario"))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Remision r = service.buscarRemision(id);
        if (r == null) {
            return ResponseEntity.notFound().build();
        }

        return respuesta(remisionPdf(a, r), r.getCodigoRemision(), descargar);
    }

    @GetMapping("/factura/{id}")
    public ResponseEntity<byte[]> factura(@PathVariable Long id,
                                          @RequestParam(defaultValue = "false") boolean descargar,
                                          HttpSession s) throws Exception {

        Alquiler a = service.buscarAlquiler(id);
        if (a == null) {
            return ResponseEntity.notFound().build();
        }
        if (!service.puedeVer(a, (String) s.getAttribute("rol"), (String) s.getAttribute("usuario"))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Factura f = service.buscarFactura(id);
        if (f == null) {
            return ResponseEntity.notFound().build();
        }

        return respuesta(facturaPdf(a, f, service.buscarRemision(id)), f.getNumeroFactura(), descargar);
    }

    private ResponseEntity<byte[]> respuesta(byte[] pdf, String nombre, boolean descargar) {
        String modo = descargar ? "attachment" : "inline";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, modo + "; filename=\"" + nombre + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    // ---------------------------------------------------------------- remisión

    private byte[] remisionPdf(Alquiler a, Remision r) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = abrir(out, "Remisión " + r.getCodigoRemision());

        encabezado(doc, "REMISIÓN DE ENTREGA", r.getCodigoRemision(), r.getFecha());
        partes(doc, a);

        doc.add(titulo("EQUIPOS ENTREGADOS"));
        PdfPTable t = new PdfPTable(new float[]{0.7f, 3.3f, 1.9f, 1.9f, 1.9f, 0.8f});
        t.setWidthPercentage(100);
        for (String h : new String[]{"ÍTEM", "EQUIPO", "CATEGORÍA", "SERIE", "INVIMA", "CANT."}) {
            t.addCell(th(h));
        }
        int n = 1;
        for (AlquilerItem item : a.getItems()) {
            Equipo e = item.getEquipo();
            t.addCell(td(String.valueOf(n++), Element.ALIGN_CENTER));
            t.addCell(td(e.getNombre(), Element.ALIGN_LEFT));
            t.addCell(td(nvl(e.getCategoria()), Element.ALIGN_LEFT));
            t.addCell(td(nvl(e.getCodigoSerial()), Element.ALIGN_LEFT));
            t.addCell(td(nvl(e.getInvima()), Element.ALIGN_LEFT));
            t.addCell(td("1", Element.ALIGN_CENTER));
        }
        doc.add(t);

        for (AlquilerItem item : a.getItems()) {
            Equipo e = item.getEquipo();
            if (e.getDescripcion() != null && !e.getDescripcion().isBlank()) {
                Paragraph desc = new Paragraph(e.getNombre() + ": " + e.getDescripcion(), fPeq);
                desc.setSpacingBefore(4);
                doc.add(desc);
            }
        }

        doc.add(titulo("PERÍODO DE ALQUILER"));
        PdfPTable per = new PdfPTable(3);
        per.setWidthPercentage(100);
        per.addCell(dato("Fecha de salida", fecha(a.getFechaInicio())));
        per.addCell(dato("Fecha estimada de devolución", fecha(a.getFechaFin())));
        per.addCell(dato("Días de alquiler", String.valueOf(a.getDias())));
        doc.add(per);

        doc.add(titulo("OBSERVACIONES"));
        doc.add(new Paragraph(nvl(r.getObservaciones()), fNormal));

        Paragraph condiciones = new Paragraph(
                "El cliente declara recibir los equipos descritos en perfecto estado operativo y se compromete "
                        + "a devolverlos en la fecha acordada y en las mismas condiciones en que fueron entregados. "
                        + "Cualquier novedad debe reportarse al soporte técnico de " + empNombre + ".",
                fPeq);
        condiciones.setSpacingBefore(10);
        doc.add(condiciones);

        firmas(doc, a);

        doc.close();
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- factura

    private byte[] facturaPdf(Alquiler a, Factura f, Remision r) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = abrir(out, tituloFactura + " " + f.getNumeroFactura());

        encabezado(doc, tituloFactura, f.getNumeroFactura(), f.getFecha());
        partes(doc, a);

        doc.add(titulo("DETALLE DEL SERVICIO"));
        PdfPTable t = new PdfPTable(new float[]{4.2f, 0.9f, 1.8f, 2.0f});
        t.setWidthPercentage(100);
        for (String h : new String[]{"DESCRIPCIÓN", "DÍAS", "VALOR / DÍA", "VALOR TOTAL"}) {
            t.addCell(th(h));
        }

        long dias = f.getDias() == null ? a.getDias() : f.getDias();
        for (AlquilerItem item : a.getItems()) {
            Equipo e = item.getEquipo();
            double valorDia = item.getValorDia() == null ? 0 : item.getValorDia();
            String descripcion = "Alquiler de " + e.getNombre() + " (Serie " + nvl(e.getCodigoSerial()) + ")\n"
                    + "Del " + fecha(a.getFechaInicio()) + " al " + fecha(a.getFechaFin());
            t.addCell(td(descripcion, Element.ALIGN_LEFT));
            t.addCell(td(String.valueOf(dias), Element.ALIGN_CENTER));
            t.addCell(td(dinero(valorDia), Element.ALIGN_RIGHT));
            t.addCell(td(dinero(valorDia * dias), Element.ALIGN_RIGHT));
        }
        doc.add(t);

        PdfPTable totales = new PdfPTable(new float[]{3f, 2.4f});
        totales.setWidthPercentage(48);
        totales.setHorizontalAlignment(Element.ALIGN_RIGHT);
        totales.setSpacingBefore(10);
        totales.addCell(td("Subtotal", Element.ALIGN_LEFT));
        totales.addCell(td(dinero(f.getSubtotal()), Element.ALIGN_RIGHT));
        totales.addCell(td("IVA (19%)", Element.ALIGN_LEFT));
        totales.addCell(td(dinero(f.getImpuestos()), Element.ALIGN_RIGHT));
        totales.addCell(celdaTotal("TOTAL A PAGAR", Element.ALIGN_LEFT));
        totales.addCell(celdaTotal(dinero(f.getTotalPagar()), Element.ALIGN_RIGHT));
        doc.add(totales);

        Paragraph nota = new Paragraph(
                "Valores expresados en pesos colombianos (COP)."
                        + (r != null ? " Remisión asociada: " + r.getCodigoRemision() + "." : ""),
                fPeq);
        nota.setSpacingBefore(14);
        doc.add(nota);

        doc.close();
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- piezas comunes

    private Document abrir(ByteArrayOutputStream out, String tituloDocumento) throws DocumentException {
        Document doc = new Document(PageSize.A4, 40, 40, 36, 60);
        PdfWriter writer = PdfWriter.getInstance(doc, out);
        writer.setPageEvent(new Pie());
        doc.addTitle(tituloDocumento);
        doc.addAuthor(empNombre);
        doc.open();
        return doc;
    }

    private void encabezado(Document doc, String titulo, String numero, LocalDate fecha) throws Exception {
        PdfPTable cab = new PdfPTable(new float[]{1.2f, 1.8f});
        cab.setWidthPercentage(100);

        PdfPCell izq = new PdfPCell();
        izq.setBackgroundColor(AZUL);
        izq.setBorder(Rectangle.NO_BORDER);
        izq.setPadding(10);
        izq.setVerticalAlignment(Element.ALIGN_MIDDLE);

        ClassPathResource logoRes = new ClassPathResource("static/img/logo.png");
        if (logoRes.exists()) {
            Image logo = Image.getInstance(logoRes.getURL());
            logo.scaleToFit(150, 60);
            izq.addElement(logo);
        } else {
            izq.addElement(new Paragraph(empNombre, new Font(Font.HELVETICA, 13, Font.BOLD, Color.WHITE)));
        }
        cab.addCell(izq);

        PdfPCell der = new PdfPCell();
        der.setBackgroundColor(AZUL);
        der.setBorder(Rectangle.NO_BORDER);
        der.setPadding(10);
        der.setVerticalAlignment(Element.ALIGN_MIDDLE);

        Paragraph pt = new Paragraph(titulo, new Font(Font.HELVETICA, 15, Font.BOLD, Color.WHITE));
        pt.setAlignment(Element.ALIGN_RIGHT);
        Paragraph pn = new Paragraph("N° " + numero, new Font(Font.HELVETICA, 12, Font.BOLD, Color.WHITE));
        pn.setAlignment(Element.ALIGN_RIGHT);
        Paragraph pf = new Paragraph("Fecha de emisión: " + fecha(fecha),
                new Font(Font.HELVETICA, 9, Font.NORMAL, Color.WHITE));
        pf.setAlignment(Element.ALIGN_RIGHT);
        der.addElement(pt);
        der.addElement(pn);
        der.addElement(pf);
        cab.addCell(der);

        doc.add(cab);
    }

    private void partes(Document doc, Alquiler a) throws DocumentException {
        PdfPTable t = new PdfPTable(2);
        t.setWidthPercentage(100);
        t.setSpacingBefore(12);
        t.addCell(caja("DATOS DEL PROVEEDOR", lineasEmpresa()));
        t.addCell(caja("DATOS DEL CLIENTE", new String[]{
                "Médico / Solicitante: " + a.getClienteNombre(),
                "Clínica / Hospital: " + a.getClinicaHospital()}));
        doc.add(t);
    }

    private String[] lineasEmpresa() {
        List<String> l = new ArrayList<>();
        l.add(empNombre);
        if (!empNit.isBlank()) {
            l.add("NIT: " + empNit);
        }
        l.add(empDireccion);
        l.add("Tel. " + empTelefono + " | " + empEmail);
        return l.toArray(new String[0]);
    }

    private void firmas(Document doc, Alquiler a) throws DocumentException {
        PdfPTable t = new PdfPTable(2);
        t.setWidthPercentage(100);
        t.setSpacingBefore(46);
        t.addCell(firma("ENTREGA", empNombre));
        t.addCell(firma("RECIBE", a.getClinicaHospital()));
        doc.add(t);
    }

    private PdfPCell firma(String rol, String entidad) {
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(10);

        Paragraph linea = new Paragraph("______________________________", fNormal);
        linea.setAlignment(Element.ALIGN_CENTER);
        Paragraph r = new Paragraph(rol, fNegrita);
        r.setAlignment(Element.ALIGN_CENTER);
        Paragraph e = new Paragraph(entidad, fNormal);
        e.setAlignment(Element.ALIGN_CENTER);
        Paragraph datos = new Paragraph("Nombre:\nC.C.:\nCargo:", fPeq);
        datos.setAlignment(Element.ALIGN_LEFT);
        datos.setSpacingBefore(6);

        c.addElement(linea);
        c.addElement(r);
        c.addElement(e);
        c.addElement(datos);
        return c;
    }

    private PdfPCell caja(String titulo, String[] lineas) {
        PdfPCell c = new PdfPCell();
        c.setBorderColor(BORDE);
        c.setBackgroundColor(GRIS);
        c.setPadding(8);
        c.addElement(new Paragraph(titulo, fSeccion));
        for (String linea : lineas) {
            c.addElement(new Paragraph(linea, fNormal));
        }
        return c;
    }

    private PdfPCell dato(String etiqueta, String valor) {
        Phrase p = new Phrase();
        p.add(new Chunk(etiqueta + "\n", fPeq));
        p.add(new Chunk(valor, fNegrita));
        PdfPCell c = new PdfPCell(p);
        c.setBorderColor(BORDE);
        c.setBackgroundColor(GRIS);
        c.setPadding(8);
        return c;
    }

    private Paragraph titulo(String texto) {
        Paragraph p = new Paragraph(texto, fSeccion);
        p.setSpacingBefore(14);
        p.setSpacingAfter(5);
        return p;
    }

    private PdfPCell th(String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fTh));
        c.setBackgroundColor(AZUL);
        c.setBorderColor(AZUL);
        c.setPadding(6);
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        return c;
    }

    private PdfPCell td(String texto, int alineacion) {
        PdfPCell c = new PdfPCell(new Phrase(nvl(texto), fNormal));
        c.setBorderColor(BORDE);
        c.setPadding(6);
        c.setHorizontalAlignment(alineacion);
        return c;
    }

    private PdfPCell celdaTotal(String texto, int alineacion) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fTotal));
        c.setBackgroundColor(VERDE);
        c.setBorderColor(VERDE);
        c.setPadding(7);
        c.setHorizontalAlignment(alineacion);
        return c;
    }

    private String fecha(LocalDate d) {
        return d == null ? "-" : d.format(FECHA);
    }

    private String dinero(Double v) {
        return String.format(Locale.forLanguageTag("es-CO"), "$ %,.0f", v == null ? 0.0 : v);
    }

    private String nvl(String s) {
        return (s == null || s.isBlank()) ? "-" : s;
    }

    /** Pie de página con los datos de la empresa en todas las hojas. */
    private class Pie extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            String texto = empNombre
                    + (empNit.isBlank() ? "" : " | NIT " + empNit)
                    + " | " + empDireccion
                    + " | Tel. " + empTelefono
                    + " | " + empEmail;
            ColumnText.showTextAligned(
                    writer.getDirectContent(),
                    Element.ALIGN_CENTER,
                    new Phrase(texto, fPeq),
                    (document.right() + document.left()) / 2,
                    document.bottom() - 20,
                    0);
        }
    }
}