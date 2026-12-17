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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.AlquilerItem;
import com.healthbiomedic.remisiones.model.Factura;
import com.healthbiomedic.remisiones.model.HistorialCambio;
import com.healthbiomedic.remisiones.repository.HistorialCambioRepository;
import com.healthbiomedic.remisiones.service.ReporteService.Barra;

/**
 * Estudio de clientes y de la empresa con todo el historial (no solo un mes):
 * quién alquila más, cuánto factura y paga cada cliente, cancelaciones, clínicas, doctores y equipos.
 * Un alquiler "cancelado" es uno que se eliminó: queda anotado en el historial de cambios.
 */
@Service
public class EstudioService {

    private static final Locale ES = Locale.forLanguageTag("es-CO");
    private static final Pattern CLIENTE = Pattern.compile("Cliente: ([^·]+)");

    private final AlquilerService alquileres;
    private final HistorialCambioRepository historial;

    public EstudioService(AlquilerService alquileres, HistorialCambioRepository historial) {
        this.alquileres = alquileres;
        this.historial = historial;
    }

    /** Una fila del estudio por cliente. */
    public record Cliente(String nombre, int alquileres, long dias, double facturado, double pagado, double saldo,
                          int cancelados, LocalDate primero, LocalDate ultimo, String equipoFavorito,
                          double participacion, String nivel) {
        public double ticket() { return alquileres == 0 ? 0 : facturado / alquileres; }
    }

    public record Cancelacion(String fecha, String usuario, String cliente, String detalle) { }

    public record Actividad(String fecha, String usuario, String accion, Long alquilerId, String detalle) { }

    /** Fila de la tabla del año: cirugías y plata de un cliente en cada mes. */
    public record FilaAnio(String cliente, int[] cirugias, double[] plata, int totalCirugias, double totalPlata) { }

    public record Estudio(String periodo, boolean anual, int totalAlquileres, int clientes, double facturado, double cobrado, double saldo,
                          double ticketPromedio, double diasPromedio, int cancelados, double tasaCancelacion,
                          Double diasPromedioPago, int clientesNuevosAnio, int clientesRecurrentes,
                          List<Cliente> tablaClientes, List<Barra> alquileresMeses, List<Barra> facturadoMeses,
                          List<Barra> clinicas, List<Barra> doctores, List<Barra> ingresoEquipos,
                          List<Barra> diasSemana, List<Cancelacion> cancelaciones, List<Barra> cancelacionesCliente,
                          List<Actividad> actividad, List<FilaAnio> anio, int[] cirugiasMes, double[] plataMes) { }

    private static double total(Factura f) {
        return f.getTotalPagar() == null ? 0 : f.getTotalPagar();
    }

    private static String nombre(String s) {
        return s == null || s.isBlank() ? "(sin nombre)" : s.trim();
    }

    /**
     * Estudio de un período: un mes (mes = 1..12) o el año completo (mes = null).
     * Cada alquiler cuenta como una cirugía y se ubica en el mes en que empieza.
     */
    public Estudio estudio(int anioEstudio, Integer mesEstudio) {
        LocalDate desde = mesEstudio == null ? LocalDate.of(anioEstudio, 1, 1) : LocalDate.of(anioEstudio, mesEstudio, 1);
        LocalDate hasta = mesEstudio == null ? LocalDate.of(anioEstudio, 12, 31) : desde.withDayOfMonth(desde.lengthOfMonth());
        String periodo = mesEstudio == null ? "Año " + anioEstudio : ReporteService.nombreMes(YearMonth.of(anioEstudio, mesEstudio));
        List<Alquiler> historico = alquileres.listarVigentes();
        List<Alquiler> todos = historico.stream().filter(a -> dentro(a.getFechaInicio(), desde, hasta)).toList();
        Map<Long, Factura> facturaDe = new HashMap<>();
        for (Factura f : alquileres.listarFacturas()) {
            if (f.getAlquiler() != null) {
                facturaDe.put(f.getAlquiler().getId(), f);
            }
        }

        // ---- cancelaciones (alquileres eliminados)
        List<HistorialCambio> eliminados = historial.findByAccionInOrderByFechaDescIdDesc(List.of("ELIMINAR", "CANCELAR")).stream()
                .filter(h -> h.getFecha() != null && dentro(h.getFecha().toLocalDate(), desde, hasta)).toList();
        Map<String, Integer> cancelPorCliente = new LinkedHashMap<>();
        List<Cancelacion> cancelaciones = new ArrayList<>();
        java.time.format.DateTimeFormatter fh = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        for (HistorialCambio h : eliminados) {
            String cli = clienteDe(h.getDetalle());
            cancelPorCliente.merge(cli, 1, Integer::sum);
            if (cancelaciones.size() < 15) {
                cancelaciones.add(new Cancelacion(h.getFecha() == null ? "" : h.getFecha().format(fh),
                        h.getUsuario(), cli, h.getDetalle()));
            }
        }

        // ---- por cliente
        Map<String, double[]> num = new LinkedHashMap<>();            // alquileres, dias, facturado, pagado
        Map<String, LocalDate[]> fechas = new HashMap<>();            // primero, último
        Map<String, Map<String, Integer>> equiposCli = new HashMap<>();
        Map<String, String> nombreBonito = new HashMap<>();
        Map<String, Integer> porClinica = new HashMap<>();
        Map<String, Integer> porDoctor = new HashMap<>();
        Map<String, Double> porEquipo = new HashMap<>();
        int[] porDia = new int[7];
        long diasTotal = 0;
        double facturado = 0;
        double cobrado = 0;
        long diasPago = 0;
        int pagosConFecha = 0;

        for (Alquiler a : todos) {
            String cli = nombre(a.getClienteNombre());
            String clave = cli.toLowerCase(ES);
            nombreBonito.putIfAbsent(clave, cli);
            double[] v = num.computeIfAbsent(clave, k -> new double[4]);
            long dias = a.getDias();
            Factura f = facturaDe.get(a.getId());
            double t = f == null ? 0 : total(f);
            v[0]++;
            v[1] += dias;
            v[2] += t;
            if (f != null && f.isPagada()) {
                v[3] += t;
                cobrado += t;
                if (f.getFechaPago() != null && f.getFecha() != null) {
                    diasPago += Math.max(0, ChronoUnit.DAYS.between(f.getFecha(), f.getFechaPago()));
                    pagosConFecha++;
                }
            }
            facturado += t;
            diasTotal += dias;

            if (a.getFechaInicio() != null) {
                LocalDate[] fx = fechas.computeIfAbsent(clave, k -> new LocalDate[2]);
                if (fx[0] == null || a.getFechaInicio().isBefore(fx[0])) {
                    fx[0] = a.getFechaInicio();
                }
                if (fx[1] == null || a.getFechaInicio().isAfter(fx[1])) {
                    fx[1] = a.getFechaInicio();
                }
                porDia[a.getFechaInicio().getDayOfWeek().getValue() - 1]++;
            }
            if (a.getClinicaHospital() != null && !a.getClinicaHospital().isBlank()) {
                porClinica.merge(a.getClinicaHospital().trim().toUpperCase(ES), 1, Integer::sum);
            }
            if (a.getDoctorNombre() != null && !a.getDoctorNombre().isBlank()) {
                porDoctor.merge(a.getDoctorNombre().trim().toUpperCase(ES), 1, Integer::sum);
            }
            for (AlquilerItem it : a.getItems()) {
                String eq = it.getEquipo().getNombre();
                equiposCli.computeIfAbsent(clave, k -> new HashMap<>()).merge(eq, 1, Integer::sum);
                porEquipo.merge(eq, (it.getValorDia() == null ? 0 : it.getValorDia()) * dias, Double::sum);
            }
        }

        // Clientes cancelados que ya no tienen alquileres también cuentan en la tabla
        for (String cli : cancelPorCliente.keySet()) {
            String clave = cli.toLowerCase(ES);
            nombreBonito.putIfAbsent(clave, cli);
            num.computeIfAbsent(clave, k -> new double[4]);
        }

        Map<String, Integer> cancelClave = new HashMap<>();
        cancelPorCliente.forEach((k, v) -> cancelClave.merge(k.toLowerCase(ES), v, Integer::sum));

        final double fact = facturado;
        int anio = anioEstudio;
        int nuevos = 0;
        int recurrentes = 0;
        List<Cliente> tabla = new ArrayList<>();
        for (Map.Entry<String, double[]> e : num.entrySet()) {
            double[] v = e.getValue();
            LocalDate[] fx = fechas.getOrDefault(e.getKey(), new LocalDate[2]);
            String fav = equiposCli.getOrDefault(e.getKey(), Map.of()).entrySet().stream()
                    .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("—");
            int n = (int) v[0];
            LocalDate primeraVez = primeraVez(historico, nombreBonito.get(e.getKey()));
            if (primeraVez != null && dentro(primeraVez, desde, hasta)) {
                nuevos++;
            }
            if (n >= 2) {
                recurrentes++;
            }
            String nivel = n >= 5 ? "Frecuente" : n >= 2 ? "Recurrente" : n == 1 ? "Nuevo" : "Solo canceló";
            tabla.add(new Cliente(nombreBonito.get(e.getKey()), n, (long) v[1], v[2], v[3], v[2] - v[3],
                    cancelClave.getOrDefault(e.getKey(), 0), fx[0], fx[1], fav,
                    fact == 0 ? 0 : v[2] / fact * 100, nivel));
        }
        tabla.sort(Comparator.comparingDouble(Cliente::facturado).reversed()
                .thenComparing(Comparator.comparingInt(Cliente::alquileres).reversed()));

        // ---- 12 meses: los del año escogido, o los 12 que terminan en el mes escogido
        List<Barra> alqMeses = new ArrayList<>();
        List<Barra> facMeses = new ArrayList<>();
        YearMonth hoy = mesEstudio == null ? YearMonth.of(anioEstudio, 12) : YearMonth.of(anioEstudio, mesEstudio);
        Map<Long, Factura> facturaTodas = facturaDe;
        for (int i = 11; i >= 0; i--) {
            YearMonth m = hoy.minusMonths(i);
            long c = historico.stream().filter(a -> a.getFechaInicio() != null && YearMonth.from(a.getFechaInicio()).equals(m)).count();
            double fm = historico.stream()
                    .filter(a -> a.getFechaInicio() != null && YearMonth.from(a.getFechaInicio()).equals(m))
                    .map(a -> facturaTodas.get(a.getId())).filter(java.util.Objects::nonNull)
                    .mapToDouble(EstudioService::total).sum();
            String et = etiquetaMes(m);
            alqMeses.add(new Barra(et, c, String.valueOf(c), 0));
            facMeses.add(new Barra(et, fm, ReporteService.compacto(fm), 0));
        }
        escalar(alqMeses);
        escalar(facMeses);

        List<Barra> dias = new ArrayList<>();
        String[] nombresDia = {"Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"};
        for (int i = 0; i < 7; i++) {
            dias.add(new Barra(nombresDia[i], porDia[i], porDia[i] + (porDia[i] == 1 ? " alquiler" : " alquileres"), 0));
        }
        escalar(dias);

        // ---- tabla del año: cliente x mes (siempre del año escogido)
        Map<String, FilaAnio> filas = new LinkedHashMap<>();
        int[] cirMes = new int[12];
        double[] plataMes = new double[12];
        for (Alquiler a : historico) {
            if (a.getFechaInicio() == null || a.getFechaInicio().getYear() != anioEstudio) {
                continue;
            }
            String cli = nombre(a.getClienteNombre());
            FilaAnio f = filas.computeIfAbsent(cli.toLowerCase(ES), k -> new FilaAnio(cli, new int[12], new double[12], 0, 0));
            int mi = a.getFechaInicio().getMonthValue() - 1;
            Factura fa = facturaDe.get(a.getId());
            double t = fa == null ? 0 : total(fa);
            f.cirugias()[mi]++;
            f.plata()[mi] += t;
            cirMes[mi]++;
            plataMes[mi] += t;
        }
        List<FilaAnio> anioTabla = filas.values().stream()
                .map(f -> new FilaAnio(f.cliente(), f.cirugias(), f.plata(),
                        java.util.Arrays.stream(f.cirugias()).sum(), java.util.Arrays.stream(f.plata()).sum()))
                .sorted(Comparator.comparingDouble(FilaAnio::totalPlata).reversed()
                        .thenComparing(Comparator.comparingInt(FilaAnio::totalCirugias).reversed()))
                .toList();

        int totalAlq = todos.size();
        int cancel = eliminados.size();
        return new Estudio(periodo, mesEstudio == null, totalAlq, (int) tabla.stream().filter(c -> c.alquileres() > 0).count(),
                facturado, cobrado, facturado - cobrado,
                totalAlq == 0 ? 0 : facturado / totalAlq,
                totalAlq == 0 ? 0 : diasTotal / (double) totalAlq,
                cancel, (totalAlq + cancel) == 0 ? 0 : cancel * 100.0 / (totalAlq + cancel),
                pagosConFecha == 0 ? null : diasPago / (double) pagosConFecha,
                nuevos, recurrentes, tabla, alqMeses, facMeses,
                top(porClinica, " alquiler", " alquileres"), top(porDoctor, " alquiler", " alquileres"),
                topDinero(porEquipo), dias, cancelaciones,
                top(cancelPorCliente, " cancelación", " cancelaciones"),
                actividad(), anioTabla, cirMes, plataMes);
    }

    private static boolean dentro(LocalDate d, LocalDate desde, LocalDate hasta) {
        return d != null && !d.isBefore(desde) && !d.isAfter(hasta);
    }

    private static LocalDate primeraVez(List<Alquiler> todos, String cliente) {
        return todos.stream().filter(a -> a.getFechaInicio() != null && cliente.equalsIgnoreCase(nombre(a.getClienteNombre())))
                .map(Alquiler::getFechaInicio).min(LocalDate::compareTo).orElse(null);
    }

    private List<Actividad> actividad() {
        java.time.format.DateTimeFormatter fh = java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm");
        List<Actividad> l = new ArrayList<>();
        for (HistorialCambio h : historial.findAllByOrderByFechaDescIdDesc(PageRequest.of(0, 12))) {
            l.add(new Actividad(h.getFecha() == null ? "" : h.getFecha().format(fh), h.getUsuario(),
                    accionTexto(h.getAccion()), h.getAlquilerId(), h.getDetalle()));
        }
        return l;
    }

    static String accionTexto(String a) {
        if (a == null) {
            return "";
        }
        return switch (a) {
            case "CREAR" -> "Alquiler creado";
            case "EDITAR" -> "Alquiler editado";
            case "ELIMINAR" -> "Alquiler borrado";
            case "CANCELAR" -> "Alquiler cancelado";
            case "CONFIRMAR" -> "Solicitud confirmada";
            case "ENTREGAR" -> "Equipo entregado";
            case "DEVOLVER" -> "Equipo devuelto";
            case "PAGO" -> "Pago";
            case "CLI_CREAR" -> "Cliente nuevo";
            case "CLI_EDITAR" -> "Cliente editado";
            case "CLI_ELIMINAR" -> "Cliente eliminado";
            default -> a;
        };
    }

    static String clienteDe(String detalle) {
        if (detalle == null) {
            return "(sin nombre)";
        }
        Matcher m = CLIENTE.matcher(detalle);
        return m.find() ? m.group(1).trim() : "(sin nombre)";
    }

    private static String etiquetaMes(YearMonth m) {
        String n = m.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
        return Character.toUpperCase(n.charAt(0)) + n.substring(1) + " " + (m.getYear() % 100);
    }

    private static List<Barra> top(Map<String, Integer> m, String uno, String varios) {
        List<Barra> l = new ArrayList<>();
        m.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(8)
                .forEach(e -> l.add(new Barra(e.getKey(), e.getValue(), e.getValue() + (e.getValue() == 1 ? uno : varios), 0)));
        escalar(l);
        return l;
    }

    private static List<Barra> topDinero(Map<String, Double> m) {
        List<Barra> l = new ArrayList<>();
        m.entrySet().stream().filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(8)
                .forEach(e -> l.add(new Barra(e.getKey(), e.getValue(), ReporteService.compacto(e.getValue()), 0)));
        escalar(l);
        return l;
    }

    private static void escalar(List<Barra> barras) {
        double max = barras.stream().mapToDouble(Barra::valor).max().orElse(0);
        for (int i = 0; i < barras.size(); i++) {
            Barra b = barras.get(i);
            barras.set(i, new Barra(b.etiqueta(), b.valor(), b.texto(), max == 0 ? 0 : b.valor() / max * 100));
        }
    }
}
