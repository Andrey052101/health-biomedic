package com.healthbiomedic.remisiones.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.AlquilerItem;
import com.healthbiomedic.remisiones.model.Equipo;
import com.healthbiomedic.remisiones.model.Factura;
import com.healthbiomedic.remisiones.repository.HistorialCambioRepository;

/**
 * Tablero del mes: solo los indicadores que mueven la empresa.
 *  - Ingresos y cirugías del mes, con la variación frente al mes anterior.
 *  - Caja: cartera por cobrar, cuánto está vencida y cuántos días tardan en pagar.
 *  - Uso de los equipos: ocupación, equipos quietos y cuánto ha recuperado cada uno de lo que costó.
 *  - Riesgo: dependencia de pocos clientes.
 *  - Lo que viene: cirugías ya agendadas en los próximos 30 días.
 * Cada cirugía (alquiler) cuenta en el mes en que empieza.
 */
@Service
public class TableroService {

    private static final Locale ES = Locale.forLanguageTag("es-CO");
    /** Con menos cirugías en 12 meses que esto, los porcentajes todavía no son confiables. */
    static final int MINIMO_CONFIABLE = 20;

    private final AlquilerService alquileres;
    private final HistorialCambioRepository historial;

    public TableroService(AlquilerService alquileres, HistorialCambioRepository historial) {
        this.alquileres = alquileres;
        this.historial = historial;
    }

    public record Punto(String etiqueta, String etiquetaLarga, double valor, String texto, double alto, boolean actual) { }

    public record UsoEquipo(Long id, String nombre, int alquileresMes, long diasMes, double ocupacionMes,
                            long dias90, double ocupacion90, LocalDate ultimoUso, double ingresoHistorico,
                            Double valorCompra, Double recuperado) {
        public boolean quieto() { return dias90 == 0; }
    }

    public record Tramo(String nombre, int cuentas, double valor, double alto) { }

    public record Saldo(String cliente, int cuentas, double saldo, long diasMasVieja) { }

    /** Hallazgo automático: tipo = bueno | alerta | info. */
    public record Hallazgo(String tipo, String titulo, String detalle) { }

    public record Tablero(YearMonth mes, String mesNombre,
                          double ingresos, Double varIngresos, int cirugias, Double varCirugias,
                          double ticket, Double varTicket, double ocupacion, Double varOcupacion,
                          double cartera, double carteraVencida, int cuentasPendientes, Double diasCobro,
                          int reservadas, double reservado, int cancelaciones,
                          List<Punto> ingresos12, List<Punto> cirugias12,
                          List<UsoEquipo> uso, int equiposQuietos, double valorQuieto,
                          List<Tramo> antiguedad, List<Saldo> saldos,
                          double participacionTop, String clienteTop, double participacionTop3, int clientes12,
                          List<Hallazgo> hallazgos, int cirugias12Total, boolean pocosDatos,
                          double inventarioValor, double recuperadoTotal) { }

    private static double total(Factura f) {
        return f == null || f.getTotalPagar() == null ? 0 : f.getTotalPagar();
    }

    /** Días del alquiler que caen entre desde y hasta (incluidos). */
    static long diasEnRango(Alquiler a, LocalDate desde, LocalDate hasta) {
        if (a.getFechaInicio() == null || a.getFechaFin() == null) {
            return 0;
        }
        LocalDate i = a.getFechaInicio().isAfter(desde) ? a.getFechaInicio() : desde;
        LocalDate f = a.getFechaFin().isBefore(hasta) ? a.getFechaFin() : hasta;
        return f.isBefore(i) ? 0 : ChronoUnit.DAYS.between(i, f) + 1;
    }

    private static boolean empiezaEn(Alquiler a, YearMonth m) {
        return a.getFechaInicio() != null && YearMonth.from(a.getFechaInicio()).equals(m);
    }

    private static Double variacion(double actual, double anterior) {
        return anterior == 0 ? null : (actual - anterior) / anterior * 100;
    }

    public Tablero tablero(YearMonth mes) {
        LocalDate hoy = LocalDate.now();
        List<Alquiler> todos = alquileres.listarVigentes();
        List<Equipo> equipos = alquileres.listarEquipos();
        Map<Long, Factura> factura = new HashMap<>();
        for (Factura f : alquileres.listarFacturas()) {
            if (f.getAlquiler() != null) {
                factura.put(f.getAlquiler().getId(), f);
            }
        }

        // ---------------- mes actual vs anterior
        YearMonth ant = mes.minusMonths(1);
        double ingresos = 0, ingresosAnt = 0;
        int cir = 0, cirAnt = 0;
        for (Alquiler a : todos) {
            if (empiezaEn(a, mes)) { cir++; ingresos += total(factura.get(a.getId())); }
            if (empiezaEn(a, ant)) { cirAnt++; ingresosAnt += total(factura.get(a.getId())); }
        }
        double ticket = cir == 0 ? 0 : ingresos / cir;
        double ticketAnt = cirAnt == 0 ? 0 : ingresosAnt / cirAnt;
        double ocup = ocupacion(todos, equipos.size(), mes.atDay(1), mes.atEndOfMonth());
        double ocupAnt = ocupacion(todos, equipos.size(), ant.atDay(1), ant.atEndOfMonth());

        // ---------------- caja
        double cartera = 0, vencida = 0;
        int pendientes = 0;
        String[] nombresTramo = {"0 a 30 días", "31 a 60 días", "61 a 90 días", "Más de 90 días"};
        double[] tramoValor = new double[4];
        int[] tramoCuentas = new int[4];
        Map<String, Saldo> saldos = new LinkedHashMap<>();
        long diasPagoSuma = 0;
        int pagos = 0;
        for (Factura f : factura.values()) {
            if (f.isPagada()) {
                if (f.getFechaPago() != null && f.getFecha() != null && !f.getFechaPago().isBefore(hoy.minusMonths(12))) {
                    diasPagoSuma += Math.max(0, ChronoUnit.DAYS.between(f.getFecha(), f.getFechaPago()));
                    pagos++;
                }
                continue;
            }
            double t = total(f);
            long edad = f.getFecha() == null ? 0 : Math.max(0, ChronoUnit.DAYS.between(f.getFecha(), hoy));
            cartera += t;
            pendientes++;
            if (edad > 30) {
                vencida += t;
            }
            int k = edad <= 30 ? 0 : edad <= 60 ? 1 : edad <= 90 ? 2 : 3;
            tramoValor[k] += t;
            tramoCuentas[k]++;
            String cli = f.getAlquiler().getClienteNombre() == null ? "(sin nombre)" : f.getAlquiler().getClienteNombre().trim();
            Saldo s = saldos.get(cli.toLowerCase(ES));
            saldos.put(cli.toLowerCase(ES), s == null ? new Saldo(cli, 1, t, edad)
                    : new Saldo(s.cliente(), s.cuentas() + 1, s.saldo() + t, Math.max(s.diasMasVieja(), edad)));
        }
        double maxTramo = java.util.Arrays.stream(tramoValor).max().orElse(0);
        List<Tramo> tramos = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            tramos.add(new Tramo(nombresTramo[i], tramoCuentas[i], tramoValor[i], maxTramo == 0 ? 0 : tramoValor[i] / maxTramo * 100));
        }
        List<Saldo> listaSaldos = saldos.values().stream().sorted(Comparator.comparingDouble(Saldo::saldo).reversed()).toList();

        // ---------------- lo que viene (próximos 30 días)
        int reservadas = 0;
        double reservado = 0;
        for (Alquiler a : todos) {
            if (a.getFechaInicio() != null && a.getFechaInicio().isAfter(hoy) && !a.getFechaInicio().isAfter(hoy.plusDays(30))) {
                reservadas++;
                reservado += total(factura.get(a.getId()));
            }
        }

        int cancel = (int) historial.findByAccionInOrderByFechaDescIdDesc(List.of("ELIMINAR", "CANCELAR")).stream()
                .filter(h -> h.getFecha() != null && YearMonth.from(h.getFecha()).equals(mes)).count();

        // ---------------- 12 meses (dos gráficas separadas: nunca dos escalas en una)
        List<Punto> ing12 = new ArrayList<>();
        List<Punto> cir12 = new ArrayList<>();
        double[] vIng = new double[12];
        int[] vCir = new int[12];
        for (int i = 0; i < 12; i++) {
            YearMonth m = mes.minusMonths(11 - i);
            for (Alquiler a : todos) {
                if (empiezaEn(a, m)) {
                    vCir[i]++;
                    vIng[i] += total(factura.get(a.getId()));
                }
            }
        }
        double maxI = java.util.Arrays.stream(vIng).max().orElse(0);
        int maxC = java.util.Arrays.stream(vCir).max().orElse(0);
        int cir12Total = 0;
        for (int i = 0; i < 12; i++) {
            YearMonth m = mes.minusMonths(11 - i);
            cir12Total += vCir[i];
            ing12.add(new Punto(corto(m), ReporteService.nombreMes(m), vIng[i], ReporteService.compacto(vIng[i]),
                    maxI == 0 ? 0 : vIng[i] / maxI * 100, i == 11));
            cir12.add(new Punto(corto(m), ReporteService.nombreMes(m), vCir[i],
                    vCir[i] + (vCir[i] == 1 ? " cirugía" : " cirugías"), maxC == 0 ? 0 : vCir[i] * 100.0 / maxC, i == 11));
        }

        // ---------------- uso y rendimiento de cada equipo
        LocalDate fin90 = mes.atEndOfMonth().isAfter(hoy) ? hoy : mes.atEndOfMonth();
        LocalDate ini90 = fin90.minusDays(89);
        int diasMes = mes.lengthOfMonth();
        List<UsoEquipo> uso = new ArrayList<>();
        int quietos = 0;
        double valorQuieto = 0, invValor = 0, recuperadoTotal = 0;
        for (Equipo e : equipos) {
            int nMes = 0;
            long dMes = 0, d90 = 0;
            LocalDate ultimo = null;
            double ingresoHist = 0;
            for (Alquiler a : todos) {
                for (AlquilerItem it : a.getItems()) {
                    if (!it.getEquipo().getId().equals(e.getId())) {
                        continue;
                    }
                    long dm = diasEnRango(a, mes.atDay(1), mes.atEndOfMonth());
                    if (dm > 0) { nMes++; dMes += dm; }
                    d90 += diasEnRango(a, ini90, fin90);
                    if (a.getFechaInicio() != null && !a.getFechaInicio().isAfter(hoy)
                            && (ultimo == null || a.getFechaInicio().isAfter(ultimo))) {
                        ultimo = a.getFechaInicio();
                    }
                    ingresoHist += (it.getValorDia() == null ? 0 : it.getValorDia()) * a.getDias();
                }
            }
            Double vc = e.getValorCompra() == null || e.getValorCompra() <= 0 ? null : e.getValorCompra();
            if (vc != null) {
                invValor += vc;
                recuperadoTotal += ingresoHist;
            }
            if (d90 == 0) {
                quietos++;
                valorQuieto += vc == null ? 0 : vc;
            }
            uso.add(new UsoEquipo(e.getId(), e.getNombre(), nMes, dMes, Math.min(1, dMes / (double) diasMes) * 100,
                    d90, Math.min(1, d90 / 90.0) * 100, ultimo, ingresoHist, vc, vc == null ? null : ingresoHist / vc * 100));
        }
        uso.sort(Comparator.comparingLong(UsoEquipo::diasMes).reversed()
                .thenComparing(Comparator.comparingLong(UsoEquipo::dias90).reversed())
                .thenComparing(UsoEquipo::nombre));

        // ---------------- concentración de clientes (12 meses)
        Map<String, Double> porCliente = new HashMap<>();
        Map<String, String> nombre = new HashMap<>();
        double ing12Total = 0;
        YearMonth desde12 = mes.minusMonths(11);
        for (Alquiler a : todos) {
            if (a.getFechaInicio() == null) {
                continue;
            }
            YearMonth m = YearMonth.from(a.getFechaInicio());
            if (m.isBefore(desde12) || m.isAfter(mes)) {
                continue;
            }
            String c = a.getClienteNombre() == null ? "(sin nombre)" : a.getClienteNombre().trim();
            double t = total(factura.get(a.getId()));
            porCliente.merge(c.toLowerCase(ES), t, Double::sum);
            nombre.putIfAbsent(c.toLowerCase(ES), c);
            ing12Total += t;
        }
        List<Map.Entry<String, Double>> rank = porCliente.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()).toList();
        double top = rank.isEmpty() || ing12Total == 0 ? 0 : rank.get(0).getValue() / ing12Total * 100;
        double top3 = ing12Total == 0 ? 0 : rank.stream().limit(3).mapToDouble(Map.Entry::getValue).sum() / ing12Total * 100;
        String clienteTop = rank.isEmpty() ? null : nombre.get(rank.get(0).getKey());

        Double diasCobro = pagos == 0 ? null : diasPagoSuma / (double) pagos;
        boolean pocos = cir12Total < MINIMO_CONFIABLE;

        List<Hallazgo> h = hallazgos(ingresos, ingresosAnt, cir, ocup, cartera, vencida, diasCobro, quietos, valorQuieto,
                equipos.size(), top, clienteTop, rank.size(), reservadas, reservado, uso, pocos, cir12Total, invValor);

        return new Tablero(mes, ReporteService.nombreMes(mes), ingresos, variacion(ingresos, ingresosAnt), cir,
                variacion(cir, cirAnt), ticket, variacion(ticket, ticketAnt), ocup * 100,
                ocupAnt == 0 ? null : (ocup - ocupAnt) * 100,
                cartera, vencida, pendientes, diasCobro, reservadas, reservado, cancel, ing12, cir12,
                uso, quietos, valorQuieto, tramos, listaSaldos, top, clienteTop, top3, rank.size(),
                h, cir12Total, pocos, invValor, recuperadoTotal);
    }

    private static double ocupacion(List<Alquiler> todos, int equipos, LocalDate desde, LocalDate hasta) {
        if (equipos == 0) {
            return 0;
        }
        long dias = 0;
        for (Alquiler a : todos) {
            dias += diasEnRango(a, desde, hasta) * a.getItems().size();
        }
        long posibles = equipos * (ChronoUnit.DAYS.between(desde, hasta) + 1);
        return Math.min(1, dias / (double) posibles);
    }

    private static String corto(YearMonth m) {
        String n = m.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
        return Character.toUpperCase(n.charAt(0)) + n.substring(1, Math.min(3, n.length())) + " " + (m.getYear() % 100);
    }

    /** Lectura automática de los números: qué está bien, qué preocupa y qué hacer. */
    private static List<Hallazgo> hallazgos(double ingresos, double ingresosAnt, int cir, double ocup, double cartera,
                                            double vencida, Double diasCobro, int quietos, double valorQuieto,
                                            int equipos, double top, String clienteTop, int clientes, int reservadas,
                                            double reservado, List<UsoEquipo> uso, boolean pocos, int cir12,
                                            double invValor) {
        List<Hallazgo> l = new ArrayList<>();
        if (pocos) {
            l.add(new Hallazgo("info", "Todavía hay pocos datos",
                    cir12 + (cir12 == 1 ? " cirugía" : " cirugías") + " en los últimos 12 meses. Los porcentajes se vuelven confiables desde unas "
                            + MINIMO_CONFIABLE + "; mientras tanto, léelos como una guía."));
        }
        if (ingresosAnt > 0) {
            double v = (ingresos - ingresosAnt) / ingresosAnt * 100;
            if (Math.abs(v) >= 10) {
                l.add(new Hallazgo(v > 0 ? "bueno" : "alerta",
                        "Ingresos " + (v > 0 ? "subieron " : "bajaron ") + Math.round(Math.abs(v)) + " % frente al mes anterior",
                        ReporteService.pesos(ingresosAnt) + " → " + ReporteService.pesos(ingresos) + "."));
            }
        }
        if (cartera > 0 && vencida / cartera >= 0.3) {
            l.add(new Hallazgo("alerta", "El " + Math.round(vencida / cartera * 100) + " % de lo que te deben tiene más de 30 días",
                    ReporteService.pesos(vencida) + " vencidos. Revisa la tabla de saldos y llama a esos clientes primero."));
        }
        if (diasCobro != null && diasCobro > 45) {
            l.add(new Hallazgo("alerta", "Los clientes tardan " + Math.round(diasCobro) + " días en pagar",
                    "Más de 45 días aprieta la caja. Considera pedir anticipo o un plazo fijo de 30 días en la cuenta de cobro."));
        }
        if (quietos > 0 && equipos > 0) {
            l.add(new Hallazgo(quietos * 2 >= equipos ? "alerta" : "info",
                    quietos + " de " + equipos + " equipos no se han alquilado en 90 días",
                    (valorQuieto > 0 ? "Hay " + ReporteService.pesos(valorQuieto) + " de inventario quieto. " : "")
                            + "Ofrécelos en combo, revisa su tarifa o considera venderlos."));
        }
        if (clientes >= 2 && top >= 50) {
            l.add(new Hallazgo("alerta", clienteTop + " es el " + Math.round(top) + " % de los ingresos del año",
                    "Depender tanto de un cliente es un riesgo: si se va, se va la mitad del negocio. Busca más clínicas."));
        } else if (clientes >= 3 && top < 35) {
            l.add(new Hallazgo("bueno", "Los ingresos están bien repartidos entre clientes",
                    "Ningún cliente pasa del 35 %: el negocio no depende de uno solo."));
        }
        if (reservadas > 0) {
            l.add(new Hallazgo("bueno", reservadas + (reservadas == 1 ? " cirugía agendada" : " cirugías agendadas") + " en los próximos 30 días",
                    ReporteService.pesos(reservado) + " ya comprometidos."));
        } else {
            l.add(new Hallazgo("info", "No hay cirugías agendadas en los próximos 30 días",
                    "Buen momento para llamar a los clientes frecuentes."));
        }
        uso.stream().filter(u -> u.recuperado() != null && u.recuperado() >= 100).findFirst()
                .ifPresent(u -> l.add(new Hallazgo("bueno", u.nombre() + " ya se pagó solo",
                        "Ha producido " + Math.round(u.recuperado()) + " % de lo que costó.")));
        if (invValor == 0) {
            l.add(new Hallazgo("info", "Falta el valor de compra de los equipos",
                    "Ponlo en Inventario para saber cuánto ha recuperado cada equipo y cuánto capital está quieto."));
        }
        if (ocup > 0 && ocup < 0.15 && !pocos) {
            l.add(new Hallazgo("alerta", "La ocupación de equipos es baja (" + Math.round(ocup * 100) + " %)",
                    "La mayoría de los días los equipos están en bodega."));
        }
        return l;
    }
}
