package com.healthbiomedic.remisiones.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.healthbiomedic.remisiones.model.Alquiler;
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
 *   - Edita o elimina solo SUS alquileres y solo mientras NO hayan iniciado.
 *   - Descarga la remisión y la factura solo de sus alquileres.
 *   - En el calendario ve qué equipos están ocupados, pero no los datos de otros clientes.
 *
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
    public List<Equipo> listarEquipos() {
        return equipoRepository.findAll(Sort.by("nombre"));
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

        if (alquilerRepository.existsByEquipoId(id)) {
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
                .map(a -> a.getEquipo().getId())
                .collect(Collectors.toSet());
    }

    // ---------- Crear ----------

    /**
     * Registra el alquiler y, en la misma transacción, genera la remisión y la factura.
     * Si algo falla, no se guarda nada.
     */
    @Transactional
    public Alquiler guardarAlquiler(Long equipoId,
                                    String clienteNombre,
                                    String clinicaHospital,
                                    LocalDate fechaInicio,
                                    LocalDate fechaFin) {

        validarDatos(clienteNombre, clinicaHospital, fechaInicio, fechaFin);

        Equipo equipo = equipoRepository.findById(equipoId)
                .orElseThrow(() -> new IllegalArgumentException("Equipo no encontrado: " + equipoId));

        double precio = precioDe(equipo);

        if (alquilerRepository.existeCruce(equipoId, fechaInicio, fechaFin)) {
            throw new IllegalStateException("El equipo ya está alquilado en esas fechas.");
        }

        long dias = ChronoUnit.DAYS.between(fechaInicio, fechaFin) + 1;
        double subtotal = dias * precio;
        double impuestos = subtotal * IVA;

        Alquiler alquiler = new Alquiler();
        alquiler.setEquipo(equipo);
        alquiler.setClienteNombre(clienteNombre.trim());
        alquiler.setClinicaHospital(clinicaHospital.trim());
        alquiler.setFechaInicio(fechaInicio);
        alquiler.setFechaFin(fechaFin);
        alquiler.setCostoTotal(subtotal);
        alquiler.setEstado("ACTIVO");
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
        factura.setValorDia(precio);
        factura.setSubtotal(subtotal);
        factura.setImpuestos(impuestos);
        factura.setTotalPagar(subtotal + impuestos);
        facturaRepository.save(factura);

        return alquiler;
    }

    // ---------- Editar ----------

    /**
     * Modifica un alquiler y recalcula su remisión y su factura.
     * Si el equipo no cambia, se conserva la tarifa congelada en la factura original;
     * si cambia, se usa la tarifa vigente del nuevo equipo.
     * Solo el administrador puede cambiar el nombre del cliente.
     */
    @Transactional
    public Alquiler actualizarAlquiler(Long id,
                                       Long equipoId,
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

        Equipo equipo = equipoRepository.findById(equipoId)
                .orElseThrow(() -> new IllegalArgumentException("Equipo no encontrado: " + equipoId));

        Factura factura = facturaRepository.findByAlquilerId(id);
        Remision remision = remisionRepository.findByAlquilerId(id);

        boolean mismoEquipo = alquiler.getEquipo() != null
                && Objects.equals(alquiler.getEquipo().getId(), equipoId);

        double precio;
        if (mismoEquipo && factura != null && factura.getValorDia() != null && factura.getValorDia() > 0) {
            precio = factura.getValorDia();
        } else {
            precio = precioDe(equipo);
        }

        if (alquilerRepository.existeCruceExcluyendo(equipoId, fechaInicio, fechaFin, id)) {
            throw new IllegalStateException("El equipo ya está alquilado en esas fechas.");
        }

        long dias = ChronoUnit.DAYS.between(fechaInicio, fechaFin) + 1;
        double subtotal = dias * precio;
        double impuestos = subtotal * IVA;

        alquiler.setEquipo(equipo);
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
            factura.setValorDia(precio);
            factura.setSubtotal(subtotal);
            factura.setImpuestos(impuestos);
            factura.setTotalPagar(subtotal + impuestos);
            facturaRepository.save(factura);
        }

        return alquiler;
    }

    // ---------- Eliminar ----------

    /** Elimina el alquiler junto con su remisión y su factura. */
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
        return "Alquiler del " + inicio + " al " + fin + ". Equipo entregado en perfecto estado operativo.";
    }
}