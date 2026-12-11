package com.healthbiomedic.remisiones.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.AlquilerItem;
import com.healthbiomedic.remisiones.model.Equipo;
import com.healthbiomedic.remisiones.model.Factura;
import com.healthbiomedic.remisiones.model.Remision;
import com.healthbiomedic.remisiones.repository.AlquilerRepository;
import com.healthbiomedic.remisiones.repository.EquipoRepository;
import com.healthbiomedic.remisiones.repository.FacturaRepository;
import com.healthbiomedic.remisiones.repository.RemisionRepository;

/**
 * POLÍTICAS POR ROL
 *
 * ADMIN
 *   - Ve, crea, edita y elimina cualquier alquiler (sin importar fechas).
 *   - Registra, edita y elimina equipos, y define las tarifas.
 *   - Descarga la remisión y la factura de cualquier alquiler.
 *
 * DOCTOR
 *   - Crea alquileres solo a su propio nombre y con fechas de hoy en adelante.
 *   - Puede pedir varios equipos en un mismo alquiler.
 *   - Edita o elimina solo SUS alquileres y solo mientras NO hayan iniciado.
 *   - Descarga la remisión y la factura solo de sus alquileres.
 *   - En el calendario ve qué equipos están ocupados, pero no los datos de otros clientes.
 *
 * Un alquiler puede tener varios equipos; cada uno guarda su tarifa por día congelada.
 * Cuando se edita un alquiler se recalculan su remisión y su factura.
 * Cuando se elimina, se eliminan también su remisión y su factura.
 */
@Service
public class AlquilerService {

    private static final double IVA = 0.19;

    private final EquipoRepository equipoRepository;
    private final AlquilerRepository alquilerRepository;
    private final FacturaRepository facturaRepository;
    private final RemisionRepository remisionRepository;

    public AlquilerService(EquipoRepository equipoRepository,
                           AlquilerRepository alquilerRepository,
                           FacturaRepository facturaRepository,
                           RemisionRepository remisionRepository) {
        this.equipoRepository = equipoRepository;
        this.alquilerRepository = alquilerRepository;
        this.facturaRepository = facturaRepository;
        this.remisionRepository = remisionRepository;
    }

    // ---------- Equipos ----------
    /** "4. Combo ..." -> 4. Sin número -> al final. */
    private static int numeroCatalogo(Equipo e) {
        String n = e.getNombre() == null ? "" : e.getNombre();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)\\.").matcher(n);
        return m.find() ? Integer.parseInt(m.group(1)) : Integer.MAX_VALUE;
    }

    public List<Equipo> listarEquipos() {
        // Orden del Excel: 1, 2, 3 ... 14 (no 1, 10, 11, 2 ...). Los que no tienen número van al final.
        return equipoRepository.findAll(Sort.by("nombre")).stream()
                .sorted(java.util.Comparator.comparingInt(AlquilerService::numeroCatalogo))
                .toList();
    }

    public Equipo guardarEquipo(Equipo equipo) {
        equipo.setId(null);
        equipo.setNombre(equipo.getNombre().trim());
        equipo.setCodigoSerial(equipo.getCodigoSerial().trim());
        equipo.setInvima(equipo.getInvima().trim());
        equipo.setCategoria(equipo.getCategoria().trim());
        if (equipo.getDescripcion() != null) {
            equipo.setDescripcion(equipo.getDescripcion().trim());
        }

        if (equipoRepository.existsByCodigoSerial(equipo.getCodigoSerial())) {
            throw new IllegalStateException(
                    "Ya existe un equipo con el número de serie " + equipo.getCodigoSerial() + ".");
        }
        return equipoRepository.save(equipo);
    }

    public Equipo cambiarPrecio(Long id, Double precioPorDia) {
        if (precioPorDia == null || precioPorDia < 0) {
            throw new IllegalArgumentException("El precio por día no es válido.");
        }
        Equipo equipo = equipoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Equipo no encontrado: " + id));
        equipo.setPrecioPorDia(precioPorDia);
        return equipoRepository.save(equipo);
    }

    public Equipo actualizarEquipo(Long id, Equipo datos) {
        Equipo equipo = equipoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Equipo no encontrado: " + id));

        String serie = datos.getCodigoSerial().trim();
        if (equipoRepository.existsByCodigoSerialAndIdNot(serie, id)) {
            throw new IllegalStateException("Ya existe otro equipo con el número de serie " + serie + ".");
        }

        equipo.setNombre(datos.getNombre().trim());
        equipo.setCodigoSerial(serie);
        equipo.setInvima(datos.getInvima().trim());
        equipo.setCategoria(datos.getCategoria().trim());
        equipo.setDescripcion(datos.getDescripcion() == null ? null : datos.getDescripcion().trim());
        equipo.setPrecioPorDia(datos.getPrecioPorDia());
        return equipoRepository.save(equipo);
    }

    public void eliminarEquipo(Long id) {
        Equipo equipo = equipoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Equipo no encontrado: " + id));

        if (alquilerRepository.existeConEquipo(id)) {
            throw new IllegalStateException("No se puede eliminar \"" + equipo.getNombre()
                    + "\": tiene alquileres registrados. Elimina primero esos alquileres.");
        }
        equipoRepository.delete(equipo);
    }

    // ---------- Consultas de alquileres ----------
    public List<Alquiler> listarAlquileres() {
        return alquilerRepository.findAll();
    }

    /** Alquileres activos, del más reciente al más antiguo. */
    public List<Alquiler> listarAlquileresActivos() {
        return alquilerRepository.findByEstado("ACTIVO").stream()
                .sorted(Comparator.comparing(Alquiler::getId).reversed())
                .toList();
    }

    public List<Alquiler> listarAlquileresDe(String clienteNombre) {
        return alquilerRepository.findAll().stream()
                .filter(a -> clienteNombre != null && clienteNombre.equalsIgnoreCase(a.getClienteNombre()))
                .sorted(Comparator.comparing(Alquiler::getId).reversed())
                .toList();
    }

    public Alquiler buscarAlquiler(Long id) {
        return alquilerRepository.findById(id).orElse(null);
    }

    // ---------- Políticas de acceso ----------

    /** El administrador ve todo; un doctor solo ve lo suyo. */
    public boolean puedeVer(Alquiler alquiler, String rol, String usuario) {
        if (alquiler == null || rol == null) {
            return false;
        }
        return "ADMIN".equals(rol)
                || (usuario != null && usuario.equalsIgnoreCase(alquiler.getClienteNombre()));
    }

    /**
     * Editar y eliminar: el administrador siempre; el doctor solo sus alquileres
     * y únicamente mientras la fecha de inicio sea posterior a hoy.
     */
    public boolean puedeModificar(Alquiler alquiler, String rol, String usuario) {
        if (alquiler == null || rol == null) {
            return false;
        }
        if ("ADMIN".equals(rol)) {
            return true;
        }
        return puedeVer(alquiler, rol, usuario)
                && alquiler.getFechaInicio() != null
                && alquiler.getFechaInicio().isAfter(LocalDate.now());
    }

    private void exigirPermisoModificar(Alquiler alquiler, String rol, String usuario) {
        if (puedeModificar(alquiler, rol, usuario)) {
            return;
        }
        if (!puedeVer(alquiler, rol, usuario)) {
            throw new IllegalStateException("No tienes permiso sobre este alquiler.");
        }
        throw new IllegalStateException(
                "Este alquiler ya inició. Solo el administrador puede modificarlo o eliminarlo.");
    }

    public Set<Long> equiposOcupadosHoy() {
        LocalDate hoy = LocalDate.now();
        return alquilerRepository.findByEstado("ACTIVO").stream()
                .filter(a -> !a.getFechaInicio().isAfter(hoy) && !a.getFechaFin().isBefore(hoy))
                .flatMap(a -> a.getItems().stream())
                .map(i -> i.getEquipo().getId())
                .collect(Collectors.toSet());
    }

    // ---------- Crear ----------

    /**
     * Registra el alquiler con uno o varios equipos y, en la misma transacción,
     * genera la remisión y la factura. Si algo falla, no se guarda nada.
     */
    @Transactional
    public Alquiler guardarAlquiler(List<Long> equipoIds,
                                    String clienteNombre,
                                    String clinicaHospital,
                                    LocalDate fechaInicio,
                                    LocalDate fechaFin) {

        validarDatos(clienteNombre, clinicaHospital, fechaInicio, fechaFin);

        List<Equipo> equipos = cargarEquipos(equipoIds);

        for (Equipo e : equipos) {
            precioDe(e);
            if (alquilerRepository.existeCruce(e.getId(), fechaInicio, fechaFin)) {
                throw new IllegalStateException(
                        "El equipo \"" + e.getNombre() + "\" ya está alquilado en esas fechas.");
            }
        }

        Alquiler alquiler = new Alquiler();
        alquiler.setClienteNombre(clienteNombre.trim());
        alquiler.setClinicaHospital(clinicaHospital.trim());
        alquiler.setFechaInicio(fechaInicio);
        alquiler.setFechaFin(fechaFin);
        alquiler.setEstado("ACTIVO");
        for (Equipo e : equipos) {
            alquiler.agregarItem(e, precioDe(e));
        }

        long dias = ChronoUnit.DAYS.between(fechaInicio, fechaFin) + 1;
        double valorDia = alquiler.getValorDiaTotal();
        double subtotal = dias * valorDia;
        double impuestos = subtotal * IVA;
        alquiler.setCostoTotal(subtotal);
        alquiler = alquilerRepository.save(alquiler);

        Remision remision = new Remision();
        remision.setAlquiler(alquiler);
        remision.setCodigoRemision(String.format("REM-%05d", alquiler.getId()));
        remision.setObservaciones(observaciones(fechaInicio, fechaFin));
        remisionRepository.save(remision);

        Factura factura = new Factura();
        factura.setAlquiler(alquiler);
        factura.setNumeroFactura(String.format("FAC-%05d", alquiler.getId()));
        factura.setDias(dias);
        factura.setValorDia(valorDia);
        factura.setSubtotal(subtotal);
        factura.setImpuestos(impuestos);
        factura.setTotalPagar(subtotal + impuestos);
        facturaRepository.save(factura);

        return alquiler;
    }

    // ---------- Editar ----------

    /**
     * Modifica un alquiler y recalcula su remisión y su factura.
     * Los equipos que se conservan mantienen su tarifa congelada;
     * los equipos nuevos usan la tarifa vigente.
     * Solo el administrador puede cambiar el nombre del cliente.
     */
    @Transactional
    public Alquiler actualizarAlquiler(Long id,
                                       List<Long> equipoIds,
                                       String clienteNombre,
                                       String clinicaHospital,
                                       LocalDate fechaInicio,
                                       LocalDate fechaFin,
                                       String rol,
                                       String usuario) {

        Alquiler alquiler = alquilerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Alquiler no encontrado: " + id));

        exigirPermisoModificar(alquiler, rol, usuario);

        boolean admin = "ADMIN".equals(rol);
        String cliente = admin ? clienteNombre : alquiler.getClienteNombre();

        validarDatos(cliente, clinicaHospital, fechaInicio, fechaFin);

        List<Equipo> equipos = cargarEquipos(equipoIds);

        // Tarifas ya congeladas de los equipos que el alquiler ya tenía
        Map<Long, Double> congeladas = new HashMap<>();
        for (AlquilerItem it : alquiler.getItems()) {
            if (it.getValorDia() != null && it.getValorDia() > 0) {
                congeladas.put(it.getEquipo().getId(), it.getValorDia());
            }
        }

        Map<Long, Double> precios = new HashMap<>();
        for (Equipo e : equipos) {
            Double congelada = congeladas.get(e.getId());
            precios.put(e.getId(), congelada != null ? congelada : precioDe(e));

            if (alquilerRepository.existeCruceExcluyendo(e.getId(), fechaInicio, fechaFin, id)) {
                throw new IllegalStateException(
                        "El equipo \"" + e.getNombre() + "\" ya está alquilado en esas fechas.");
            }
        }

        Factura factura = facturaRepository.findByAlquilerId(id);
        Remision remision = remisionRepository.findByAlquilerId(id);

        // Quita los equipos que ya no están y agrega los nuevos
        Set<Long> nuevos = precios.keySet();
        alquiler.getItems().removeIf(it -> !nuevos.contains(it.getEquipo().getId()));
        Set<Long> yaEstan = alquiler.getItems().stream()
                .map(it -> it.getEquipo().getId())
                .collect(Collectors.toSet());
        for (Equipo e : equipos) {
            if (!yaEstan.contains(e.getId())) {
                alquiler.agregarItem(e, precios.get(e.getId()));
            }
        }

        long dias = ChronoUnit.DAYS.between(fechaInicio, fechaFin) + 1;
        double valorDia = alquiler.getValorDiaTotal();
        double subtotal = dias * valorDia;
        double impuestos = subtotal * IVA;

        alquiler.setClienteNombre(cliente.trim());
        alquiler.setClinicaHospital(clinicaHospital.trim());
        alquiler.setFechaInicio(fechaInicio);
        alquiler.setFechaFin(fechaFin);
        alquiler.setCostoTotal(subtotal);
        alquiler = alquilerRepository.save(alquiler);

        if (remision != null) {
            remision.setObservaciones(observaciones(fechaInicio, fechaFin));
            remisionRepository.save(remision);
        }

        if (factura != null) {
            factura.setDias(dias);
            factura.setValorDia(valorDia);
            factura.setSubtotal(subtotal);
            factura.setImpuestos(impuestos);
            factura.setTotalPagar(subtotal + impuestos);
            facturaRepository.save(factura);
        }

        return alquiler;
    }

    // ---------- Eliminar ----------

    /** Elimina el alquiler junto con sus equipos, su remisión y su factura. */
    @Transactional
    public void eliminarAlquiler(Long id, String rol, String usuario) {
        Alquiler alquiler = alquilerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Alquiler no encontrado: " + id));

        exigirPermisoModificar(alquiler, rol, usuario);

        Factura factura = facturaRepository.findByAlquilerId(id);
        if (factura != null) {
            facturaRepository.delete(factura);
        }
        Remision remision = remisionRepository.findByAlquilerId(id);
        if (remision != null) {
            remisionRepository.delete(remision);
        }
        alquilerRepository.delete(alquiler);
    }

    // ---------- Facturas y remisiones (por id de alquiler; null si no existe) ----------
    public Factura buscarFactura(Long alquilerId) {
        return facturaRepository.findByAlquilerId(alquilerId);
    }

    public Remision buscarRemision(Long alquilerId) {
        return remisionRepository.findByAlquilerId(alquilerId);
    }

    public Double totalFacturado() {
        return facturaRepository.findAll().stream()
                .map(Factura::getTotalPagar)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .sum();
    }

    // ---------- Utilidades ----------
    private List<Equipo> cargarEquipos(List<Long> equipoIds) {
        Set<Long> ids = new LinkedHashSet<>();
        if (equipoIds != null) {
            for (Long id : equipoIds) {
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Selecciona al menos un equipo.");
        }

        List<Equipo> lista = new ArrayList<>();
        for (Long id : ids) {
            lista.add(equipoRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Equipo no encontrado: " + id)));
        }
        return lista;
    }

    private void validarDatos(String cliente, String clinica, LocalDate inicio, LocalDate fin) {
        if (cliente == null || cliente.isBlank()) {
            throw new IllegalArgumentException("Indica el nombre del médico o solicitante.");
        }
        if (clinica == null || clinica.isBlank()) {
            throw new IllegalArgumentException("Indica la clínica u hospital de destino.");
        }
        if (inicio == null || fin == null) {
            throw new IllegalArgumentException("Indica la fecha de inicio y la fecha final.");
        }
        if (fin.isBefore(inicio)) {
            throw new IllegalArgumentException("La fecha final no puede ser anterior a la inicial.");
        }
    }

    private double precioDe(Equipo equipo) {
        double precio = equipo.getPrecioPorDia() == null ? 0 : equipo.getPrecioPorDia();
        if (precio <= 0) {
            throw new IllegalStateException(
                    "El equipo \"" + equipo.getNombre() + "\" aún no tiene tarifa por día. "
                            + "El administrador debe definirla antes de alquilarlo.");
        }
        return precio;
    }

    private String observaciones(LocalDate inicio, LocalDate fin) {
        return "Alquiler del " + inicio + " al " + fin + ". Equipos entregados en perfecto estado operativo.";
    }
}