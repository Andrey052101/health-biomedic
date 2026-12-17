package com.healthbiomedic.remisiones.service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.AlquilerItem;
import com.healthbiomedic.remisiones.model.Equipo;
import com.healthbiomedic.remisiones.model.Factura;
import com.healthbiomedic.remisiones.model.Remision;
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


/**
 * Arma la remisión y la cuenta de cobro en PDF con un mismo diseño profesional
 * y los colores del manual de identidad (incluye la casilla del registro INVIMA).
 * Si el alquiler tiene varios equipos, cada uno sale en su propia fila.
 * Las rutas y los permisos están en PdfController.
 */
@Service
public class PdfService {

    // Colores oficiales (manual de identidad Health Biomedic)
    private static final Color HB_OSCURO = new Color(0, 56, 23);     // #003817
    private static final Color HB_MEDIO = new Color(2, 104, 66);     // #026842
    private static final Color HB_VERDE = new Color(0, 157, 113);    // #009D71
    private static final Color HB_MENTA = new Color(230, 255, 247);  // fondo suave derivado de #98FFE0

    private static final Color HB_CLARO = new Color(152, 255, 224);  // #98FFE0
    private static final Color FILA = new Color(246, 250, 248);      // filas alternas
    private static final Color BORDE = new Color(196, 222, 211);
    private static final Color LINEA = new Color(222, 232, 227);
    private static final Color TEXTO = new Color(31, 31, 31);
    private static final Color TEXTO_SUAVE = new Color(89, 89, 89);

    private static final String LOGO = "static/img/logo_health_biomedic.png";

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Font fNormal = new Font(Font.HELVETICA, 9, Font.NORMAL, TEXTO);
    private final Font fNegrita = new Font(Font.HELVETICA, 9, Font.BOLD, TEXTO);
    private final Font fTh = new Font(Font.HELVETICA, 8.5f, Font.BOLD, Color.WHITE);
    private final Font fContenido = new Font(Font.HELVETICA, 7.5f, Font.NORMAL, TEXTO_SUAVE);
    private final Font fItem = new Font(Font.HELVETICA, 9, Font.BOLD, HB_OSCURO);
    private final Font fPeq = new Font(Font.HELVETICA, 8, Font.NORMAL, TEXTO_SUAVE);
    private final Font fTotal = new Font(Font.HELVETICA, 10, Font.BOLD, Color.WHITE);
    private final Font fCantidad = new Font(Font.HELVETICA, 7.5f, Font.BOLD, HB_MEDIO);
    private final Font fCodigo = new Font(Font.HELVETICA, 8, Font.BOLD, HB_MEDIO);
    private final Font fClave = new Font(Font.HELVETICA, 8, Font.NORMAL, TEXTO_SUAVE);
    private final Font fClaveVerde = new Font(Font.HELVETICA, 8, Font.BOLD, HB_MEDIO);
    private final Font fRotuloVerde = new Font(Font.HELVETICA, 9, Font.BOLD, HB_MEDIO);
    private final Font fNegritaVerde = new Font(Font.HELVETICA, 9, Font.BOLD, HB_OSCURO);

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

    // ---------------------------------------------------------------- empresa que emite

    /**
     * Empresa a nombre de la cual sale el documento: Health Biomedic (propia) o un cliente
     * tercerizado de la sección "Clientes", con su logo.
     */
    public record Emisor(String nombre, String nit, String direccion, String ciudad, String telefono,
                         String email, byte[] logo, boolean propia) {
        String nitTexto() { return nit == null || nit.isBlank() ? "" : nit; }
    }

    /** Health Biomedic, con los datos de application.properties. */
    public Emisor propia() {
        return new Emisor(empNombre, empNit, empDireccion, empCiudad, empTelefono, empEmail, null, true);
    }

    /** Un cliente tercerizado; lo que no tenga lleno queda en blanco. */
    public Emisor de(com.healthbiomedic.remisiones.model.Empresa e) {
        return new Emisor(e.getNombre(), e.getNit(), e.getDireccion(),
                e.getCiudad() == null ? empCiudad : e.getCiudad(), e.getTelefono(), e.getEmail(), e.getLogo(), false);
    }

    // ---------------------------------------------------------------- remisión

    public byte[] remisionPdf(Alquiler a, Remision r, Factura f) throws Exception {
        return remisionPdf(a, r, f, propia(), true);
    }

    public byte[] facturaPdf(Alquiler a, Factura f, Remision r) throws Exception {
        return facturaPdf(a, f, r, propia());
    }

    /**
     * Remisión: lo que se entrega a la clínica, con las piezas de cada equipo.
     * Con precios=false no muestra valores (algunas clínicas la piden así).
     */
    public byte[] remisionPdf(Alquiler a, Remision r, Factura f, Emisor em, boolean precios) throws Exception {
        return remisionPdf(a, r, f, em, precios, true);
    }

    /** Con datosPaciente=false no muestra la cédula ni la EPS (para logística). */
    public byte[] remisionPdf(Alquiler a, Remision r, Factura f, Emisor em, boolean precios, boolean datosPaciente)
            throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = abrir(out, "Remisión " + r.getCodigoRemision(), em);

        encabezado(doc, em, "REMISIÓN", "DE EQUIPOS MÉDICOS", r.getCodigoRemision(), r.getFecha(),
                f != null ? "Cuenta de cobro: " + f.getNumeroCobro() : null);
        partes(doc, a, datosPaciente);

        long dias = (f != null && f.getDias() != null) ? f.getDias() : a.getDias();
        doc.add(titulo("EQUIPOS DESPACHADOS", 14));
        doc.add(tablaEquipos(a, dias, precios ? Modo.REMISION_CON_PRECIO : Modo.REMISION_SIN_PRECIO));

        if (precios) {
            double subtotal = (f != null && f.getSubtotal() != null) ? f.getSubtotal() : calcularSubtotal(a, dias);
            double iva = (f != null && f.getImpuestos() != null) ? f.getImpuestos() : subtotal * 0.19;
            double total = (f != null && f.getTotalPagar() != null) ? f.getTotalPagar() : subtotal + iva;
            resumen(doc, subtotal, iva, total, "TOTAL");
        }

        String obs = r.getObservaciones();
        doc.add(titulo("OBSERVACIONES", 12));
        PdfPTable tn = new PdfPTable(1);
        tn.setWidthPercentage(100);
        PdfPCell notas = new PdfPCell(new Phrase(obs == null || obs.isBlank() ? " " : obs, fNormal));
        notas.setBorderColor(BORDE);
        notas.setPadding(8);
        notas.setMinimumHeight(40);
        tn.addCell(notas);
        doc.add(tn);

        nota(doc, "El cliente declara recibir los equipos descritos en perfecto estado de funcionamiento, con sus "
                + "accesorios completos, y se compromete a devolverlos en la fecha acordada y en las mismas condiciones. "
                + "Cualquier novedad debe reportarse de inmediato al soporte técnico de " + conPunto(em.nombre()));

        PdfPTable firmas = new PdfPTable(new float[]{1f, 0.12f, 1f});
        firmas.setWidthPercentage(100);
        firmas.setSpacingBefore(14);
        firmas.setKeepTogether(true);
        firmas.addCell(bloqueFirma("ENTREGA", em.nombre()));
        firmas.addCell(vacia(1));
        firmas.addCell(bloqueFirma("RECIBE", "Cliente / institución"));
        doc.add(firmas);

        doc.close();
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- cuenta de cobro

    private static final DateTimeFormatter FECHA_LARGA =
            DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-CO"));

    /**
     * Cuenta de cobro (no es factura electrónica de venta).
     * Lleva: "debe a", valor en letras, detalle con IVA, datos para consignar y firma.
     */
    public byte[] facturaPdf(Alquiler a, Factura f, Remision r, Emisor em) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String numero = f.getNumeroCobro();
        Document doc = abrir(out, tituloFactura + " " + numero, em);

        encabezado(doc, em, tituloFactura.toUpperCase(Locale.forLanguageTag("es-CO")), "ALQUILER DE EQUIPOS MÉDICOS",
                numero, f.getFecha(), r != null ? "Remisión: " + r.getCodigoRemision() : null);
        partes(doc, a);

        double total = f.getTotalPagar() == null ? 0 : f.getTotalPagar();

        // Debe a ... la suma de ...
        PdfPTable debe = new PdfPTable(new float[]{1.3f, 5.7f});
        debe.setWidthPercentage(100);
        debe.setSpacingBefore(14);
        debe.addCell(rotulo("DEBE A"));
        debe.addCell(dato(new Phrase(em.nombre() + (em.nitTexto().isBlank() ? "" : "  ·  NIT " + em.nitTexto()), fNegrita)));
        debe.addCell(rotulo("LA SUMA DE"));
        debe.addCell(dato(new Phrase(NumeroEnLetras.pesos(total) + "  (" + dinero(total) + ")", fNegritaVerde)));
        debe.addCell(rotulo("POR CONCEPTO DE"));
        debe.addCell(dato(new Phrase("Alquiler de equipos médicos del " + fecha(a.getFechaInicio()) + " al "
                + fecha(a.getFechaFin()) + " (" + diasTexto(a.getDias()) + "), según el siguiente detalle.", fNormal)));
        doc.add(debe);

        long dias = f.getDias() == null ? a.getDias() : f.getDias();
        doc.add(titulo("DETALLE DEL SERVICIO", 14));
        doc.add(tablaEquipos(a, dias, Modo.COBRO));
        resumen(doc, f.getSubtotal() == null ? 0 : f.getSubtotal(),
                f.getImpuestos() == null ? 0 : f.getImpuestos(), total, "TOTAL A PAGAR");

        // Los datos bancarios configurados son de Health Biomedic: no se ponen en documentos de otra empresa
        if (em.propia() && (!banco.isBlank() || !cuentaNumero.isBlank())) {
            doc.add(titulo("DATOS PARA EL PAGO", 12));
            PdfPTable pago = new PdfPTable(new float[]{1.3f, 2.2f, 1.3f, 2.2f});
            pago.setWidthPercentage(100);
            pago.addCell(rotulo("BANCO"));
            pago.addCell(dato(new Phrase(banco, fNormal)));
            pago.addCell(rotulo("TIPO DE CUENTA"));
            pago.addCell(dato(new Phrase(cuentaTipo, fNormal)));
            pago.addCell(rotulo("NÚMERO"));
            pago.addCell(dato(new Phrase(cuentaNumero, fNegrita)));
            pago.addCell(rotulo("TITULAR"));
            pago.addCell(dato(new Phrase(cuentaTitular.isBlank() ? empNombre : cuentaTitular, fNormal)));
            doc.add(pago);
        }

        nota(doc, "Este documento es una cuenta de cobro y no constituye factura electrónica de venta. "
                + "Valores en pesos colombianos (COP); la tarifa es por día e incluye IVA del 19 %. "
                + em.ciudad() + ", " + (f.getFecha() == null ? "" : f.getFecha().format(FECHA_LARGA)) + ".");

        PdfPTable firma = new PdfPTable(new float[]{1f, 0.12f, 1f});
        firma.setWidthPercentage(100);
        firma.setSpacingBefore(40);
        firma.setKeepTogether(true);
        PdfPCell lf = lineaFirma("Firma autorizada\n" + em.nombre() + (em.nitTexto().isBlank() ? "" : "  ·  NIT " + em.nitTexto()));
        firma.addCell(lf);
        firma.addCell(vacia(2));
        doc.add(firma);

        doc.close();
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- piezas del diseño

    private enum Modo { REMISION_CON_PRECIO, REMISION_SIN_PRECIO, COBRO }

    /**
     * Remisión con precio: # | Equipo y piezas | Serie | Registro INVIMA | Días | Valor.
     * Remisión sin precio: # | Equipo y piezas | Serie | Registro INVIMA | Días.
     * Cuenta de cobro:     # | Equipo y accesorios | Serie | Registro INVIMA | Días | Valor día | Valor total.
     */
    private PdfPTable tablaEquipos(Alquiler a, long dias, Modo modo) throws DocumentException {
        float[] anchos;
        String[] cab;
        if (modo == Modo.COBRO) {
            anchos = new float[]{0.45f, 3.3f, 1.45f, 1.55f, 0.6f, 1.35f, 1.5f};
            cab = new String[]{"#", "EQUIPO Y ACCESORIOS", "SERIE", "REGISTRO INVIMA", "DÍAS", "VALOR DÍA", "VALOR TOTAL"};
        } else if (modo == Modo.REMISION_CON_PRECIO) {
            anchos = new float[]{0.45f, 4.2f, 1.45f, 1.6f, 0.6f, 1.55f};
            cab = new String[]{"#", "EQUIPO Y PIEZAS", "SERIE", "REGISTRO INVIMA", "DÍAS", "VALOR"};
        } else {
            anchos = new float[]{0.45f, 5.4f, 1.5f, 1.65f, 0.6f};
            cab = new String[]{"#", "EQUIPO Y PIEZAS", "SERIE", "REGISTRO INVIMA", "DÍAS"};
        }
        PdfPTable t = new PdfPTable(anchos);
        t.setWidthPercentage(100);
        t.setHeaderRows(1);
        for (int i = 0; i < cab.length; i++) {
            int al = i == 1 ? Element.ALIGN_LEFT : (i >= 5 ? Element.ALIGN_RIGHT : Element.ALIGN_CENTER);
            PdfPCell c = new PdfPCell(new Phrase(cab[i], fTh));
            c.setBackgroundColor(HB_OSCURO);
            c.setBorder(Rectangle.NO_BORDER);
            c.setPaddingTop(6);
            c.setPaddingBottom(7);
            c.setPaddingLeft(5);
            c.setPaddingRight(5);
            c.setHorizontalAlignment(al);
            c.setVerticalAlignment(Element.ALIGN_MIDDLE);
            t.addCell(c);
        }

        int n = 1;
        for (AlquilerItem item : a.getItems()) {
            Equipo e = item.getEquipo();
            double valorDia = item.getValorDia() == null ? 0 : item.getValorDia();
            Color fondo = (n % 2 == 0) ? FILA : Color.WHITE;

            t.addCell(fila(new Phrase(String.valueOf(n++), fItem), Element.ALIGN_CENTER, fondo));
            t.addCell(celdaEquipo(e, item.getListaPiezas(), modo != Modo.COBRO, fondo));
            t.addCell(fila(new Phrase(texto(e.getCodigoSerial()), fCodigo), Element.ALIGN_CENTER, fondo));
            t.addCell(casillaInvima(e, fondo));
            t.addCell(fila(new Phrase(String.valueOf(dias), fNormal), Element.ALIGN_CENTER, fondo));
            if (modo == Modo.COBRO) {
                t.addCell(fila(new Phrase(dinero(valorDia), fNormal), Element.ALIGN_RIGHT, fondo));
            }
            if (modo != Modo.REMISION_SIN_PRECIO) {
                t.addCell(fila(new Phrase(dinero(valorDia * dias), fNegrita), Element.ALIGN_RIGHT, fondo));
            }
        }
        return t;
    }

    /**
     * Nombre del equipo y, debajo, sus piezas con cantidad. En la remisión las piezas salen en una
     * lista (desglose de lo que se entrega); si el equipo no tiene piezas cargadas, sale su descripción.
     */
    private PdfPCell celdaEquipo(Equipo e, java.util.List<com.healthbiomedic.remisiones.model.Piezas.Pieza> piezas,
                                 boolean desglose, Color fondo) {
        PdfPCell c = fila(new Phrase(""), Element.ALIGN_LEFT, fondo);
        c.setPaddingBottom(8);
        Paragraph nombre = new Paragraph(e.getNombre(), fNegrita);
        c.addElement(nombre);
        if (desglose && !piezas.isEmpty()) {
            PdfPTable lp = new PdfPTable(new float[]{0.55f, 5f});
            lp.setWidthPercentage(100);
            lp.setSpacingBefore(3);
            for (var p : piezas) {
                PdfPCell q = new PdfPCell(new Phrase(String.valueOf(p.cantidad()), fCantidad));
                q.setBorder(Rectangle.NO_BORDER);
                q.setHorizontalAlignment(Element.ALIGN_RIGHT);
                q.setPaddingTop(1);
                q.setPaddingBottom(1);
                q.setPaddingRight(6);
                lp.addCell(q);
                PdfPCell d = new PdfPCell(new Phrase(p.nombre(), fContenido));
                d.setBorder(Rectangle.NO_BORDER);
                d.setPaddingTop(1);
                d.setPaddingBottom(1);
                lp.addCell(d);
            }
            c.addElement(lp);
        } else if (e.getDescripcion() != null && !e.getDescripcion().isBlank()) {
            Paragraph d = new Paragraph(e.getDescripcion(), fContenido);
            d.setLeading(9.5f);
            c.addElement(d);
        } else if (!piezas.isEmpty()) {
            Paragraph d = new Paragraph(piezas.stream().map(p -> p.cantidad() + " " + p.nombre())
                    .collect(java.util.stream.Collectors.joining(" / ")), fContenido);
            d.setLeading(9.5f);
            c.addElement(d);
        }
        return c;
    }

    /**
     * Registro INVIMA del equipo. Si todavía no lo tiene, queda un recuadro en blanco
     * para escribirlo a mano al despachar.
     */
    private PdfPCell casillaInvima(Equipo e, Color fondo) {
        String v = e.getInvima();
        boolean falta = v == null || v.isBlank() || v.toUpperCase(Locale.ROOT).startsWith("POR-REGISTRAR");
        if (!falta) {
            return fila(new Phrase(v, fCodigo), Element.ALIGN_CENTER, fondo);
        }
        PdfPTable recuadro = new PdfPTable(1);
        recuadro.setWidthPercentage(100);
        PdfPCell blanco = new PdfPCell(new Phrase(" ", fCodigo));
        blanco.setBorderColor(BORDE);
        blanco.setBackgroundColor(Color.WHITE);
        blanco.setFixedHeight(18);
        recuadro.addCell(blanco);
        PdfPCell c = fila(new Phrase(""), Element.ALIGN_CENTER, fondo);
        c.addElement(recuadro);
        return c;
    }

    /** Valor en letras a la izquierda y cuadro de totales a la derecha. */
    private void resumen(Document doc, double subtotal, double iva, double total, String textoTotal)
            throws DocumentException {
        PdfPTable t = new PdfPTable(new float[]{4.35f, 0.25f, 1.7f, 1.5f});
        t.setWidthPercentage(100);
        t.setSpacingBefore(10);
        t.setKeepTogether(true);

        PdfPCell letras = new PdfPCell();
        letras.setRowspan(3);
        letras.setBorder(Rectangle.LEFT);
        letras.setBorderColorLeft(HB_VERDE);
        letras.setBorderWidthLeft(2.5f);
        letras.setBackgroundColor(HB_MENTA);
        letras.setPadding(8);
        letras.setPaddingLeft(10);
        letras.setVerticalAlignment(Element.ALIGN_MIDDLE);
        letras.addElement(new Paragraph("VALOR EN LETRAS", fRotuloVerde));
        Paragraph pl = new Paragraph(NumeroEnLetras.pesos(total), fNegrita);
        pl.setSpacingBefore(2);
        letras.addElement(pl);
        t.addCell(letras);

        t.addCell(sinBorde(3));
        t.addCell(totalEtiqueta("Subtotal", false));
        t.addCell(totalValor(dinero(subtotal), false));
        t.addCell(totalEtiqueta("IVA 19 %", false));
        t.addCell(totalValor(dinero(iva), false));
        t.addCell(totalEtiqueta(textoTotal, true));
        t.addCell(totalValor(dinero(total), true));
        doc.add(t);
    }

    /** Dos cuadros lado a lado: a quién se le presta el servicio y los datos del procedimiento. */
    private void partes(Document doc, Alquiler a) throws DocumentException {
        partes(doc, a, true);
    }

    private void partes(Document doc, Alquiler a, boolean datosPaciente) throws DocumentException {
        PdfPTable t = new PdfPTable(new float[]{1f, 0.06f, 1f});
        t.setWidthPercentage(100);
        t.setSpacingBefore(14);

        t.addCell(cuadro("CLIENTE", new String[][]{
                {"Razón social / nombre", a.getClienteNombre()},
                {"Clínica / hospital", a.getClinicaHospital()},
                {"Médico tratante", a.getDoctorNombre()}}));
        t.addCell(sinBorde(1));
        t.addCell(cuadro("SERVICIO", new String[][]{
                {"Paciente", a.getPaciente()},
                {"Documento del paciente", datosPaciente ? a.getCedulaPaciente() : "Reservado"},
                {"EPS", datosPaciente ? a.getEps() : "Reservado"},
                {"Período del alquiler", fecha(a.getFechaInicio()) + "  al  " + fecha(a.getFechaFin())
                        + "   (" + diasTexto(a.getDias()) + ")"}}));
        doc.add(t);
    }

    private PdfPCell cuadro(String titulo, String[][] filas) {
        PdfPTable in = new PdfPTable(new float[]{1.25f, 2f});
        in.setWidthPercentage(100);
        PdfPCell h = new PdfPCell(new Phrase(titulo, fRotuloVerde));
        h.setColspan(2);
        h.setBorder(Rectangle.BOTTOM);
        h.setBorderColorBottom(HB_VERDE);
        h.setBorderWidthBottom(1.2f);
        h.setPaddingBottom(5);
        h.setPaddingLeft(0);
        in.addCell(h);
        for (String[] f : filas) {
            PdfPCell k = new PdfPCell(new Phrase(f[0], fClave));
            k.setBorder(Rectangle.BOTTOM);
            k.setBorderColorBottom(LINEA);
            k.setPaddingTop(5);
            k.setPaddingBottom(5);
            k.setPaddingLeft(0);
            in.addCell(k);
            PdfPCell v = new PdfPCell(new Phrase(texto(f[1]), fNegrita));
            v.setBorder(Rectangle.BOTTOM);
            v.setBorderColorBottom(LINEA);
            v.setPaddingTop(5);
            v.setPaddingBottom(5);
            in.addCell(v);
        }
        PdfPCell c = new PdfPCell(in);
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(0);
        return c;
    }

    /** Logo y datos de la empresa a la izquierda; a la derecha, el recuadro con el tipo de documento y su número. */
    private void encabezado(Document doc, Emisor em, String tipo, String subtitulo, String numero, LocalDate fechaDoc,
                            String relacionado) throws Exception {
        PdfPTable cab = new PdfPTable(new float[]{1.55f, 1f});
        cab.setWidthPercentage(100);

        PdfPCell izq = new PdfPCell();
        izq.setBorder(Rectangle.NO_BORDER);
        izq.setPadding(0);
        Image logo = null;
        if (em.propia()) {
            ClassPathResource logoRes = new ClassPathResource(LOGO);
            if (logoRes.exists()) {
                logo = Image.getInstance(logoRes.getURL());
            }
        } else if (em.logo() != null) {
            try {
                logo = Image.getInstance(em.logo());
            } catch (Exception ex) {
                logo = null; // imagen dañada: se muestra solo el nombre
            }
        }
        if (logo != null) {
            logo.scaleToFit(175, 62);
            izq.addElement(logo);
        } else if (em.propia()) {
            izq.addElement(new Paragraph("HEALTH BIOMEDIC", new Font(Font.HELVETICA, 16, Font.BOLD, HB_OSCURO)));
        }
        Paragraph emp = new Paragraph(em.nombre(), new Font(Font.HELVETICA, logo == null && !em.propia() ? 15 : 10,
                Font.BOLD, HB_OSCURO));
        emp.setSpacingBefore(6);
        izq.addElement(emp);
        StringBuilder sb = new StringBuilder();
        if (!em.nitTexto().isBlank()) {
            sb.append("NIT ").append(em.nitTexto()).append("\n");
        }
        if (em.direccion() != null && !em.direccion().isBlank()) {
            sb.append(em.direccion()).append("\n");
        }
        String contacto = java.util.stream.Stream.of(
                        em.telefono() == null || em.telefono().isBlank() ? null : "Tel. " + em.telefono(), em.email())
                .filter(x -> x != null && !x.isBlank()).collect(java.util.stream.Collectors.joining("  ·  "));
        sb.append(contacto);
        Paragraph datosEmp = new Paragraph(sb.toString(), fPeq);
        datosEmp.setLeading(10.5f);
        izq.addElement(datosEmp);
        cab.addCell(izq);

        // Recuadro del documento
        PdfPTable caja = new PdfPTable(new float[]{1f, 1.15f});
        caja.setWidthPercentage(100);
        PdfPCell t1 = new PdfPCell();
        t1.setColspan(2);
        t1.setBackgroundColor(HB_OSCURO);
        t1.setBorder(Rectangle.NO_BORDER);
        t1.setPaddingTop(8);
        t1.setPaddingBottom(9);
        t1.setPaddingLeft(10);
        t1.setPaddingRight(10);
        Paragraph pt = new Paragraph(tipo, new Font(Font.HELVETICA, 15, Font.BOLD, Color.WHITE));
        pt.setAlignment(Element.ALIGN_CENTER);
        t1.addElement(pt);
        Paragraph ps = new Paragraph(subtitulo, new Font(Font.HELVETICA, 7.5f, Font.BOLD, HB_CLARO));
        ps.setAlignment(Element.ALIGN_CENTER);
        t1.addElement(ps);
        caja.addCell(t1);
        caja.addCell(campoCaja("No."));
        caja.addCell(valorCaja(new Phrase(numero, new Font(Font.HELVETICA, 12, Font.BOLD, HB_MEDIO))));
        caja.addCell(campoCaja("Fecha de expedición"));
        caja.addCell(valorCaja(new Phrase(fecha(fechaDoc), fNegrita)));
        caja.addCell(campoCaja("Ciudad"));
        caja.addCell(valorCaja(new Phrase(texto(em.ciudad()), fNormal)));
        if (relacionado != null) {
            PdfPCell rel = new PdfPCell(new Phrase(relacionado, fPeq));
            rel.setColspan(2);
            rel.setBorder(Rectangle.LEFT | Rectangle.RIGHT | Rectangle.BOTTOM);
            rel.setBorderColor(BORDE);
            rel.setBackgroundColor(HB_MENTA);
            rel.setHorizontalAlignment(Element.ALIGN_CENTER);
            rel.setPadding(4);
            caja.addCell(rel);
        }
        PdfPCell der = new PdfPCell(caja);
        der.setBorder(Rectangle.NO_BORDER);
        der.setPadding(0);
        der.setVerticalAlignment(Element.ALIGN_TOP);
        cab.addCell(der);
        doc.add(cab);

        PdfPTable linea = new PdfPTable(new float[]{1f, 3f});
        linea.setWidthPercentage(100);
        linea.setSpacingBefore(12);
        PdfPCell l1 = new PdfPCell();
        l1.setFixedHeight(3);
        l1.setBorder(Rectangle.NO_BORDER);
        l1.setBackgroundColor(HB_VERDE);
        PdfPCell l2 = new PdfPCell();
        l2.setFixedHeight(3);
        l2.setBorder(Rectangle.NO_BORDER);
        l2.setBackgroundColor(HB_OSCURO);
        linea.addCell(l1);
        linea.addCell(l2);
        doc.add(linea);
    }

    private PdfPCell campoCaja(String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fClave));
        c.setBorder(Rectangle.LEFT | Rectangle.BOTTOM);
        c.setBorderColor(BORDE);
        c.setPadding(5);
        c.setPaddingLeft(8);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private PdfPCell valorCaja(Phrase p) {
        PdfPCell c = new PdfPCell(p);
        c.setBorder(Rectangle.RIGHT | Rectangle.BOTTOM);
        c.setBorderColor(BORDE);
        c.setPadding(5);
        c.setPaddingRight(8);
        c.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    /** Título de sección: texto verde con una línea fina debajo. */
    private PdfPTable titulo(String texto, float espacioAntes) {
        PdfPTable t = new PdfPTable(1);
        t.setWidthPercentage(100);
        t.setSpacingBefore(espacioAntes);
        t.setSpacingAfter(5);
        PdfPCell c = new PdfPCell(new Phrase(texto, fRotuloVerde));
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColorBottom(HB_VERDE);
        c.setBorderWidthBottom(1.2f);
        c.setPaddingLeft(0);
        c.setPaddingBottom(4);
        t.addCell(c);
        return t;
    }

    /** Recuadro de firma con nombre, documento y fecha para diligenciar a mano. */
    private PdfPCell bloqueFirma(String rol, String deParte) {
        PdfPTable in = new PdfPTable(1);
        in.setWidthPercentage(100);
        PdfPCell h = new PdfPCell(new Phrase(rol, fTh));
        h.setBackgroundColor(HB_OSCURO);
        h.setBorder(Rectangle.NO_BORDER);
        h.setPadding(5);
        h.setPaddingLeft(8);
        in.addCell(h);
        for (String campo : new String[]{"Nombre:", "C.C.:", "Fecha y hora:"}) {
            PdfPCell c = new PdfPCell(new Phrase(campo, fClave));
            c.setBorder(Rectangle.BOTTOM | Rectangle.LEFT | Rectangle.RIGHT);
            c.setBorderColor(BORDE);
            c.setMinimumHeight(21);
            c.setPaddingLeft(8);
            c.setVerticalAlignment(Element.ALIGN_BOTTOM);
            in.addCell(c);
        }
        PdfPCell espacio = new PdfPCell(new Phrase(" "));
        espacio.setBorder(Rectangle.LEFT | Rectangle.RIGHT);
        espacio.setBorderColor(BORDE);
        espacio.setMinimumHeight(34);
        in.addCell(espacio);
        PdfPCell linea = new PdfPCell(new Phrase("Firma  ·  " + deParte, fPeq));
        linea.setBorder(Rectangle.BOTTOM | Rectangle.LEFT | Rectangle.RIGHT);
        linea.setBorderColor(BORDE);
        linea.setHorizontalAlignment(Element.ALIGN_CENTER);
        linea.setPaddingBottom(6);
        in.addCell(linea);
        PdfPCell c = new PdfPCell(in);
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(0);
        return c;
    }

    private PdfPCell lineaFirma(String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fPeq));
        c.setBorder(Rectangle.TOP);
        c.setBorderColor(HB_OSCURO);
        c.setBorderWidthTop(0.8f);
        c.setPaddingTop(5);
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        return c;
    }

    private void nota(Document doc, String texto) throws DocumentException {
        Paragraph p = new Paragraph(texto, fPeq);
        p.setSpacingBefore(10);
        p.setLeading(10.5f);
        doc.add(p);
    }

    private PdfPCell rotulo(String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fClaveVerde));
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(LINEA);
        c.setBackgroundColor(HB_MENTA);
        c.setPadding(6);
        c.setPaddingLeft(8);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private PdfPCell dato(Phrase p) {
        PdfPCell c = new PdfPCell(p);
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(LINEA);
        c.setPadding(6);
        c.setPaddingLeft(10);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private PdfPCell fila(Phrase contenido, int alineacion, Color fondo) {
        PdfPCell c = new PdfPCell(contenido);
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(LINEA);
        c.setBackgroundColor(fondo);
        c.setPaddingTop(6);
        c.setPaddingBottom(7);
        c.setPaddingLeft(5);
        c.setPaddingRight(5);
        c.setHorizontalAlignment(alineacion);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private PdfPCell totalEtiqueta(String texto, boolean fuerte) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fuerte ? fTotal : fClave));
        c.setBorder(fuerte ? Rectangle.NO_BORDER : Rectangle.BOTTOM);
        c.setBorderColor(LINEA);
        if (fuerte) {
            c.setBackgroundColor(HB_OSCURO);
        }
        c.setPadding(6);
        c.setPaddingLeft(8);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private PdfPCell totalValor(String texto, boolean fuerte) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fuerte ? fTotal : fNegrita));
        c.setBorder(fuerte ? Rectangle.NO_BORDER : Rectangle.BOTTOM);
        c.setBorderColor(LINEA);
        if (fuerte) {
            c.setBackgroundColor(HB_OSCURO);
        }
        c.setPadding(6);
        c.setPaddingRight(8);
        c.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private PdfPCell sinBorde(int filas) {
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        c.setRowspan(filas);
        return c;
    }

    private String diasTexto(long d) {
        return d + (d == 1 ? " día" : " días");
    }

    private String texto(String s) {
        return (s == null || s.isBlank()) ? "—" : s;
    }

    /** Termina la frase con punto sin repetirlo ("S.A.S." no queda "S.A.S.."). */
    private String conPunto(String s) {
        return s.endsWith(".") ? s : s + ".";
    }

    private double calcularSubtotal(Alquiler a, long dias) {
        return a.getItems().stream()
                .mapToDouble(i -> i.getValorDia() == null ? 0 : i.getValorDia())
                .sum() * dias;
    }

    // ---------------------------------------------------------------- piezas comunes

    private Document abrir(ByteArrayOutputStream out, String tituloDocumento, Emisor em) throws DocumentException {
        Document doc = new Document(PageSize.A4, 36, 36, 30, 56);
        PdfWriter writer = PdfWriter.getInstance(doc, out);
        writer.setPageEvent(new Pie(em));
        doc.addTitle(tituloDocumento);
        doc.addAuthor(em.nombre());
        doc.open();
        return doc;
    }

    private PdfPCell vacia(int colspan) {
        PdfPCell c = new PdfPCell();
        c.setColspan(colspan);
        c.setBorder(Rectangle.NO_BORDER);
        return c;
    }

    private String fecha(LocalDate d) {
        return d == null ? "-" : d.format(FECHA);
    }

    private String dinero(Double v) {
        return String.format(Locale.forLanguageTag("es-CO"), "$ %,.0f", v == null ? 0.0 : v);
    }

    /** Pie de página con el slogan y los datos de la empresa en todas las hojas. */
    private class Pie extends PdfPageEventHelper {
        private final Emisor em;

        Pie(Emisor em) {
            this.em = em;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            float centro = (document.right() + document.left()) / 2;
            if (em.propia()) {
                ColumnText.showTextAligned(
                        writer.getDirectContent(), Element.ALIGN_CENTER,
                        new Phrase("CALIDAD DE SERVICIO, CALIDAD DE VIDA",
                                new Font(Font.HELVETICA, 7.5f, Font.BOLD, HB_MEDIO)),
                        centro, document.bottom() - 18, 0);
            }
            String texto = java.util.stream.Stream.of(em.nombre(),
                            em.nitTexto().isBlank() ? null : "NIT " + em.nitTexto(), em.direccion(),
                            em.telefono() == null || em.telefono().isBlank() ? null : "Tel. " + em.telefono(), em.email())
                    .filter(x -> x != null && !x.isBlank())
                    .collect(java.util.stream.Collectors.joining(" | "));
            ColumnText.showTextAligned(
                    writer.getDirectContent(), Element.ALIGN_CENTER,
                    new Phrase(texto, fPeq),
                    centro, document.bottom() - 30, 0);
            ColumnText.showTextAligned(
                    writer.getDirectContent(), Element.ALIGN_RIGHT,
                    new Phrase("Página " + writer.getPageNumber(), fPeq),
                    document.right(), document.bottom() - 18, 0);
        }
    }
}
