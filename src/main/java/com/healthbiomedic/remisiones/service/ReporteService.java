package com.healthbiomedic.remisiones.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.AlquilerItem;
import com.healthbiomedic.remisiones.model.Equipo;
import com.healthbiomedic.remisiones.model.Factura;

/** Indicadores del tablero y exportación a Excel. */
@Service
public class ReporteService {

    private static final Locale ES = Locale.forLanguageTag("es-CO");

    private final AlquilerService alquileres;

    public ReporteService(AlquilerService alquileres) {
        this.alquileres = alquileres;
    }

    public static String nombreMes(YearMonth m) {
        String n = m.getMonth().getDisplayName(TextStyle.FULL, ES);
        return Character.toUpperCase(n.charAt(0)) + n.substring(1) + " " + m.getYear();
    }

    /** Días del alquiler que caen dentro del mes. */
    static long diasEnMes(Alquiler a, YearMonth mes) {
        if (a.getFechaInicio() == null || a.getFechaFin() == null) {
            return 0;
        }
        LocalDate ini = a.getFechaInicio().isAfter(mes.atDay(1)) ? a.getFechaInicio() : mes.atDay(1);
        LocalDate fin = a.getFechaFin().isBefore(mes.atEndOfMonth()) ? a.getFechaFin() : mes.atEndOfMonth();
        return fin.isBefore(ini) ? 0 : fin.toEpochDay() - ini.toEpochDay() + 1;
    }

    private static double total(Factura f) {
        return f.getTotalPagar() == null ? 0 : f.getTotalPagar();
    }

    /** Alquileres que tienen al menos un día dentro del mes. */
    public List<Alquiler> alquileresDelMes(YearMonth mes) {
        return alquileres.listarAlquileres().stream()
                .filter(a -> diasEnMes(a, mes) > 0)
                .sorted(Comparator.comparing(Alquiler::getFechaInicio).thenComparing(Alquiler::getId))
                .toList();
    }

    /** Cuentas de cobro emitidas en el mes. */
    public List<Factura> facturasDelMes(YearMonth mes) {
        return alquileres.listarFacturas().stream()
                .filter(f -> f.getFecha() != null && YearMonth.from(f.getFecha()).equals(mes))
                .sorted(Comparator.comparing(Factura::getFecha).thenComparing(Factura::getId))
                .toList();
    }

    public record Barra(String etiqueta, double valor, String texto, double porcentaje) {}

    public record SaldoCliente(String cliente, int cuentas, double saldo) {}

    public record Tablero(YearMonth mes, double ingresos, double cobrado, double pendienteMes, int alquileres,
                          double ocupacion, int equipos, List<Barra> masAlquilados, List<Barra> ocupacionEquipos,
                          List<Barra> ingresosMeses, List<SaldoCliente> saldos, double saldoTotal) {}

    public Tablero tablero(YearMonth mes) {
        List<Factura> facturas = facturasDelMes(mes);
        double ingresos = facturas.stream().mapToDouble(ReporteService::total).sum();
        double cobrado = facturas.stream().filter(Factura::isPagada).mapToDouble(ReporteService::total).sum();

        List<Alquiler> delMes = alquileresDelMes(mes);
        List<Equipo> equipos = alquileres.listarEquipos();
        Map<Long, Long> diasPorEquipo = new LinkedHashMap<>();
        Map<Long, Integer> vecesPorEquipo = new LinkedHashMap<>();
        Map<Long, String> nombres = new LinkedHashMap<>();
        for (Equipo e : equipos) {
            diasPorEquipo.put(e.getId(), 0L);
            vecesPorEquipo.put(e.getId(), 0);
            nombres.put(e.getId(), e.getNombre());
        }
        for (Alquiler a : delMes) {
            if (!"ACTIVO".equals(a.getEstado())) {
                continue;
            }
            long d = diasEnMes(a, mes);
            for (AlquilerItem it : a.getItems()) {
                Long id = it.getEquipo().getId();
                diasPorEquipo.merge(id, d, Long::sum);
                vecesPorEquipo.merge(id, 1, Integer::sum);
                nombres.putIfAbsent(id, it.getEquipo().getNombre());
            }
        }
        int diasMes = mes.lengthOfMonth();
        long diasOcupados = diasPorEquipo.values().stream().mapToLong(Long::longValue).sum();
        double ocupacion = equipos.isEmpty() ? 0 : Math.min(1.0, diasOcupados / (double) (equipos.size() * diasMes));

        List<Barra> masAlquilados = new ArrayList<>();
        vecesPorEquipo.entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<Long, Integer>comparingByValue().reversed()
                        .thenComparing(e -> -diasPorEquipo.get(e.getKey())))
                .limit(8)
                .forEach(e -> masAlquilados.add(new Barra(nombres.get(e.getKey()), e.getValue(),
                        e.getValue() + (e.getValue() == 1 ? " alquiler" : " alquileres") + " · "
                                + diasPorEquipo.get(e.getKey()) + (diasPorEquipo.get(e.getKey()) == 1 ? " día" : " días"), 0)));
        escalar(masAlquilados);

        List<Barra> ocupacionEquipos = new ArrayList<>();
        diasPorEquipo.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
                .forEach(e -> {
                    double p = Math.min(1.0, e.getValue() / (double) diasMes);
                    ocupacionEquipos.add(new Barra(nombres.get(e.getKey()), p,
                            Math.round(p * 100) + " % · " + e.getValue() + " de " + diasMes + " días", p * 100));
                });

        List<Barra> ingresosMeses = new ArrayList<>();
        List<Factura> todas = alquileres.listarFacturas();
        for (int i = 5; i >= 0; i--) {
            YearMonth m = mes.minusMonths(i);
            double v = todas.stream().filter(f -> f.getFecha() != null && YearMonth.from(f.getFecha()).equals(m))
                    .mapToDouble(ReporteService::total).sum();
            String n = m.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
            ingresosMeses.add(new Barra(Character.toUpperCase(n.charAt(0)) + n.substring(1) + " " + (m.getYear() % 100),
                    v, compacto(v), 0));
        }
        escalar(ingresosMeses);

        List<SaldoCliente> saldos = saldosPorCliente();
        double saldoTotal = saldos.stream().mapToDouble(SaldoCliente::saldo).sum();

        return new Tablero(mes, ingresos, cobrado, ingresos - cobrado, delMes.size(), ocupacion, equipos.size(),
                masAlquilados, ocupacionEquipos, ingresosMeses, saldos, saldoTotal);
    }

    private static void escalar(List<Barra> barras) {
        double max = barras.stream().mapToDouble(Barra::valor).max().orElse(0);
        for (int i = 0; i < barras.size(); i++) {
            Barra b = barras.get(i);
            barras.set(i, new Barra(b.etiqueta(), b.valor(), b.texto(), max == 0 ? 0 : b.valor() / max * 100));
        }
    }

    /** Lo que debe cada cliente: suma de sus cuentas de cobro pendientes (de todos los meses). */
    public List<SaldoCliente> saldosPorCliente() {
        Map<String, double[]> m = new LinkedHashMap<>();
        for (Factura f : alquileres.listarFacturas()) {
            if (f.isPagada() || f.getAlquiler() == null) {
                continue;
            }
            double[] v = m.computeIfAbsent(f.getAlquiler().getClienteNombre(), k -> new double[2]);
            v[0]++;
            v[1] += total(f);
        }
        return m.entrySet().stream()
                .map(e -> new SaldoCliente(e.getKey(), (int) e.getValue()[0], e.getValue()[1]))
                .sorted(Comparator.comparingDouble(SaldoCliente::saldo).reversed())
                .toList();
    }

    /** $ 61,2 M · $ 850 mil · $ 0 (para etiquetas cortas en gráficas). */
    public static String compacto(double v) {
        if (v >= 1_000_000) {
            return "$ " + String.format(ES, "%.1f", v / 1_000_000).replace('.', ',') + " M";
        }
        if (v >= 1_000) {
            return "$ " + Math.round(v / 1_000) + " mil";
        }
        return "$ " + Math.round(v);
    }

    public static String pesos(double v) {
        return "$ " + String.format(ES, "%,.0f", v).replace(',', '.').replace('\u00a0', '.');
    }

    // ------------------------------------------------------------------ Excel

    public byte[] excel(YearMonth mes) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Estilos st = new Estilos(wb);
            Map<Long, Factura> pagos = alquileres.facturasPorAlquiler();

            // Hoja 1: alquileres del mes
            Sheet h1 = wb.createSheet("Alquileres");
            titulo(h1, st, "Alquileres de " + nombreMes(mes), 14);
            String[] c1 = {"#", "Cliente", "Clínica / Hospital", "Doctor", "Paciente", "Equipos", "Inicio", "Fin",
                    "Días totales", "Días en el mes", "Subtotal", "IVA 19 %", "Total", "Pago"};
            encabezado(h1, st, c1);
            int r = 3;
            for (Alquiler a : alquileresDelMes(mes)) {
                Row f = h1.createRow(r++);
                Factura fa = pagos.get(a.getId());
                double sub = a.getCostoTotal() == null ? 0 : a.getCostoTotal();
                num(f, 0, a.getId(), st.entero);
                txt(f, 1, a.getClienteNombre(), st.texto);
                txt(f, 2, a.getClinicaHospital(), st.texto);
                txt(f, 3, a.getDoctorNombre(), st.texto);
                txt(f, 4, a.getPaciente(), st.texto);
                txt(f, 5, a.getNombresEquipos(), st.texto);
                fecha(f, 6, a.getFechaInicio(), st.fecha);
                fecha(f, 7, a.getFechaFin(), st.fecha);
                num(f, 8, a.getDias(), st.entero);
                num(f, 9, diasEnMes(a, mes), st.entero);
                num(f, 10, sub, st.dinero);
                num(f, 11, fa != null && fa.getImpuestos() != null ? fa.getImpuestos() : sub * 0.19, st.dinero);
                num(f, 12, fa != null ? total(fa) : sub * 1.19, st.dinero);
                txt(f, 13, fa == null ? "—" : (fa.isPagada() ? "Pagada" : "Pendiente"), st.texto);
            }
            totales(h1, st, r, new int[] {10, 11, 12});
            anchos(h1, 6, 26, 26, 22, 22, 44, 12, 12, 10, 10, 16, 14, 16, 12);

            // Hoja 2: facturación (cuentas de cobro emitidas en el mes)
            Sheet h2 = wb.createSheet("Facturación");
            titulo(h2, st, "Cuentas de cobro emitidas en " + nombreMes(mes), 9);
            encabezado(h2, st, new String[] {"Cuenta de cobro", "Fecha", "Alquiler", "Cliente", "Subtotal", "IVA 19 %",
                    "Total", "Estado", "Fecha de pago"});
            r = 3;
            for (Factura fa : facturasDelMes(mes)) {
                Row f = h2.createRow(r++);
                txt(f, 0, fa.getNumeroCobro(), st.texto);
                fecha(f, 1, fa.getFecha(), st.fecha);
                num(f, 2, fa.getAlquiler() == null ? 0 : fa.getAlquiler().getId(), st.entero);
                txt(f, 3, fa.getAlquiler() == null ? "" : fa.getAlquiler().getClienteNombre(), st.texto);
                num(f, 4, fa.getSubtotal() == null ? 0 : fa.getSubtotal(), st.dinero);
                num(f, 5, fa.getImpuestos() == null ? 0 : fa.getImpuestos(), st.dinero);
                num(f, 6, total(fa), st.dinero);
                txt(f, 7, fa.isPagada() ? "Pagada" : "Pendiente", st.texto);
                fecha(f, 8, fa.getFechaPago(), st.fecha);
            }
            totales(h2, st, r, new int[] {4, 5, 6});
            anchos(h2, 16, 12, 10, 30, 16, 14, 16, 12, 14);

            // Hoja 3: saldo por cliente (todas las cuentas pendientes, de cualquier mes)
            Sheet h3 = wb.createSheet("Saldo por cliente");
            titulo(h3, st, "Saldo pendiente por cliente al " + LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")), 3);
            encabezado(h3, st, new String[] {"Cliente", "Cuentas pendientes", "Saldo"});
            r = 3;
            for (SaldoCliente s : saldosPorCliente()) {
                Row f = h3.createRow(r++);
                txt(f, 0, s.cliente(), st.texto);
                num(f, 1, s.cuentas(), st.entero);
                num(f, 2, s.saldo(), st.dinero);
            }
            totales(h3, st, r, new int[] {1, 2});
            anchos(h3, 34, 18, 18);

            wb.write(out);
            return out.toByteArray();
        }
    }

    private static final class Estilos {
        final CellStyle titulo, cab, texto, entero, dinero, fecha, totalTxt, totalDinero;

        Estilos(XSSFWorkbook wb) {
            XSSFColor verde = new XSSFColor(new byte[] {(byte) 0x00, (byte) 0x38, (byte) 0x17});
            XSSFColor menta = new XSSFColor(new byte[] {(byte) 0xE4, (byte) 0xF3, (byte) 0xEF});
            Font ft = wb.createFont();
            ft.setBold(true);
            ft.setFontHeightInPoints((short) 14);
            ft.setColor(IndexedColors.DARK_GREEN.getIndex());
            titulo = wb.createCellStyle();
            titulo.setFont(ft);

            Font fb = wb.createFont();
            fb.setBold(true);
            fb.setColor(IndexedColors.WHITE.getIndex());
            XSSFCellStyle c = wb.createCellStyle();
            c.setFont(fb);
            c.setFillForegroundColor(verde);
            c.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            c.setWrapText(true);
            cab = c;

            texto = borde(wb.createCellStyle());
            entero = borde(wb.createCellStyle());
            entero.setDataFormat(wb.createDataFormat().getFormat("0"));
            dinero = borde(wb.createCellStyle());
            dinero.setDataFormat(wb.createDataFormat().getFormat("\"$\" #,##0"));
            fecha = borde(wb.createCellStyle());
            fecha.setDataFormat(wb.createDataFormat().getFormat("dd/mm/yyyy"));

            Font fbn = wb.createFont();
            fbn.setBold(true);
            XSSFCellStyle t1 = wb.createCellStyle();
            t1.setFont(fbn);
            t1.setFillForegroundColor(menta);
            t1.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            totalTxt = t1;
            XSSFCellStyle t2 = wb.createCellStyle();
            t2.cloneStyleFrom(t1);
            t2.setDataFormat(wb.createDataFormat().getFormat("\"$\" #,##0"));
            totalDinero = t2;
        }

        private static CellStyle borde(CellStyle s) {
            s.setBorderBottom(BorderStyle.THIN);
            s.setBottomBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
            return s;
        }
    }

    private static void titulo(Sheet h, Estilos st, String texto, int columnas) {
        Cell c = h.createRow(0).createCell(0);
        c.setCellValue(texto);
        c.setCellStyle(st.titulo);
        h.addMergedRegion(new CellRangeAddress(0, 0, 0, columnas - 1));
        h.createRow(1).createCell(0).setCellValue("HEALTHBIOMEDIC S.A.S. · generado el "
                + LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
    }

    private static void encabezado(Sheet h, Estilos st, String[] columnas) {
        Row r = h.createRow(2);
        for (int i = 0; i < columnas.length; i++) {
            Cell c = r.createCell(i);
            c.setCellValue(columnas[i]);
            c.setCellStyle(st.cab);
        }
        h.createFreezePane(0, 3);
        h.setAutoFilter(new CellRangeAddress(2, 2, 0, columnas.length - 1));
    }

    private static void totales(Sheet h, Estilos st, int fila, int[] columnas) {
        Row r = h.createRow(fila);
        Cell c0 = r.createCell(0);
        c0.setCellValue("TOTAL");
        c0.setCellStyle(st.totalTxt);
        for (int col : columnas) {
            Cell c = r.createCell(col);
            String letra = org.apache.poi.ss.util.CellReference.convertNumToColString(col);
            if (fila > 3) {
                c.setCellFormula("SUM(" + letra + "4:" + letra + fila + ")");
            } else {
                c.setCellValue(0);
            }
            c.setCellStyle(col == 1 && h.getSheetName().startsWith("Saldo") ? st.totalTxt : st.totalDinero);
        }
    }

    private static void anchos(Sheet h, int... caracteres) {
        for (int i = 0; i < caracteres.length; i++) {
            h.setColumnWidth(i, caracteres[i] * 256);
        }
    }

    private static void txt(Row r, int col, String v, CellStyle s) {
        Cell c = r.createCell(col);
        c.setCellValue(v == null ? "" : v);
        c.setCellStyle(s);
    }

    private static void num(Row r, int col, double v, CellStyle s) {
        Cell c = r.createCell(col);
        c.setCellValue(v);
        c.setCellStyle(s);
    }

    private static void fecha(Row r, int col, LocalDate v, CellStyle s) {
        Cell c = r.createCell(col);
        if (v != null) {
            c.setCellValue(v);
        }
        c.setCellStyle(s);
    }
}
