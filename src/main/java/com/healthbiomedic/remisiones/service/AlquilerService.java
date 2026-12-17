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
import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.AlquilerRepository;
import com.healthbiomedic.remisiones.repository.EquipoRepository;
import com.healthbiomedic.remisiones.repository.FacturaRepository;
import com.healthbiomedic.remisiones.repository.RemisionRepository;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;

/**
 * POLÍTICAS POR ROL
 *
 * SUPER ADMIN y ADMIN (en sesión ambos son "ADMIN")
 *   - Ven, crean, editan y eliminan cualquier alquiler (sin importar fechas).
 *   - Registran, editan y eliminan equipos, y definen las tarifas.
 *   - Descargan la remisión y la cuenta de cobro de cualquier alquiler.
 *   - (Solo el SUPER ADMIN gestiona usuarios y roles; eso está en UsuarioService.)
 *
 * CLIENTE (empresa)
 *   - Solicita alquileres a nombre de su empresa, con fechas de hoy en adelante.
 *   - NO puede editarlos ni eliminarlos: cualquier cambio lo hace un administrador.
 *   - Ve y descarga solo los documentos de sus alquileres.
 *
 * DOCTOR
 *   - Solo consulta: ve los alquileres donde figura como médico y descarga sus documentos.
 *   - No crea, edita ni elimina alquileres.
 *
 * En el calendario todos ven qué equipos están ocupados, pero no los datos de alquileres ajenos.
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
    private final UsuarioRepository usuarioRepository;
    private final com.healthbiomedic.remisiones.repository.EmpresaRepository empresaRepository;

    public AlquilerService(EquipoRepository equipoRepository,
                           AlquilerRepository alquilerRepository,
                           FacturaRepository facturaRepository,
                           RemisionRepository remisionRepository,
                           UsuarioRepository usuarioRepository,
                           com.healthbiomedic.remisiones.repository.EmpresaRepository empresaRepository) {
        this.empresaRepository = empresaRepository;
        this.equipoRepository = equipoRepository;
        this.alquilerRepository = alquilerRepository;
        this.facturaRepository = facturaRepository;
        this.remisionRepository = remisionRepository;
        this.usuarioRepository = usuarioRepository;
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

    public Equipo buscarEquipo(Long id) {
        return id == null ? null : equipoRepository.findById(id).orElse(null);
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

    /** Reemplaza la lista de piezas del equipo (no cambia las remisiones ya hechas). */
    @Transactional
    public Equipo guardarPiezas(Long id, List<String> cantidades, List<String> nombres) {
        Equipo equipo = equipoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Equipo no encontrado: " + id));
        equipo.setPiezas(com.healthbiomedic.remisiones.model.Piezas.escribir(cantidades, nombres));
        return equipoRepository.save(equipo);
    }

    /** Guarda la EPS del paciente. */
    @Transactional
    public Alquiler ponerEps(Long id, String eps) {
        Alquiler a = alquilerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Alquiler no encontrado: " + id));
        a.setEps(texto(eps, 120));
        return alquilerRepository.save(a);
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

    /** Datos de inventario (sin tocar la tarifa de alquiler). */
    @Transactional
    public Equipo actualizarInventario(Long id, String nombre, String serie, String invima, String categoria,
                                       String descripcion, Double valorCompra) {
        Equipo equipo = equipoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Equipo no encontrado: " + id));
        if (nombre == null || nombre.isBlank() || serie == null || serie.isBlank()
                || invima == null || invima.isBlank() || categoria == null || categoria.isBlank()) {
            throw new IllegalArgumentException("Nombre, serie, registro INVIMA y categoría son obligatorios.");
        }
        if (valorCompra != null && valorCompra < 0) {
            throw new IllegalArgumentException("El valor de compra no puede ser negativo.");
        }
        String s = serie.trim();
        if (equipoRepository.existsByCodigoSerialAndIdNot(s, id)) {
            throw new IllegalStateException("Ya existe otro equipo con el número de serie " + s + ".");
        }
        equipo.setNombre(nombre.trim());
        equipo.setCodigoSerial(s);
        equipo.setInvima(invima.trim());
        equipo.setCategoria(categoria.trim());
        String d = descripcion == null ? null : descripcion.trim();
        if (d != null && d.length() > 600) {
            throw new IllegalArgumentException("La descripción no puede superar 600 caracteres.");
        }
        equipo.setDescripcion(d == null || d.isEmpty() ? null : d);
        equipo.setValorCompra(valorCompra);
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

    /** Sin los cancelados: es lo que cuenta para ingresos, ocupación y estadísticas. */
    public List<Alquiler> listarVigentes() {
        return alquilerRepository.findAll().stream().filter(a -> !a.isCancelado()).toList();
    }

    /** Alquileres activos, del más reciente al más antiguo. */
    public List<Alquiler> listarAlquileresActivos() {
        return alquilerRepository.findByEstadoIn(Alquiler.OCUPAN).stream()
                .sorted(Comparator.comparing(Alquiler::getId).reversed())
                .toList();
    }

    /** Alquileres que la persona puede ver (como cliente que lo pidió o como médico asignado). */
    public List<Alquiler> listarAlquileresDe(Long usuarioId, String rol) {
        if (usuarioId == null) {
            return List.of();
        }
        Map<Long, Alquiler> vistos = new java.util.LinkedHashMap<>();
        alquilerRepository.findDeCuenta(usuarioId).forEach(a -> vistos.put(a.getId(), a));
        // Un cliente vinculado a una empresa ve también los alquileres a nombre de ella (de cualquier usuario suyo)
        String empresa = "CLIENTE".equals(rol) ? empresaDe(usuarioId) : null;
        if (empresa != null) {
            alquilerRepository.findByClienteNombreIgnoreCase(empresa).forEach(a -> vistos.put(a.getId(), a));
        }
        return vistos.values().stream()
                .filter(a -> puedeVer(a, rol, usuarioId))
                .sorted(Comparator.comparing(Alquiler::getId).reversed())
                .toList();
    }

    /** Nombre de la empresa (sección Clientes) a la que está vinculada una cuenta, o null. */
    public String empresaDe(Long usuarioId) {
        if (usuarioId == null) {
            return null;
        }
        Usuario u = usuarioRepository.findById(usuarioId).orElse(null);
        if (u == null || u.getEmpresaId() == null || !Usuario.CLIENTE.equals(u.getRol())) {
            return null;
        }
        return empresaRepository.findById(u.getEmpresaId()).map(e -> e.getNombre()).orElse(null);
    }

    public Alquiler buscarAlquiler(Long id) {
        return alquilerRepository.findById(id).orElse(null);
    }

    // ---------- Políticas de acceso ----------

    /**
     * El administrador ve todo. Cada persona ve los alquileres a su nombre (como cliente)
     * y, si es doctor, también aquellos donde figura como médico.
     */
    public boolean puedeVer(Alquiler alquiler, String rol, Long usuarioId) {
        if (alquiler == null || rol == null) {
            return false;
        }
        // Personal interno: administración, logística y contabilidad ven todos (qué datos, lo decide Permisos)
        if ("ADMIN".equals(rol) || "LOGISTICA".equals(rol) || "CONTABILIDAD".equals(rol)) {
            return true;
        }
        if (usuarioId == null) {
            return false;
        }
        // Se compara la cuenta (id), no el nombre: el nombre se puede editar en el perfil.
        if (usuarioId.equals(alquiler.getClienteId())) {
            return true;
        }
        // Cuenta de cliente vinculada por un administrador a la empresa que figura en el alquiler
        if ("CLIENTE".equals(rol)) {
            String empresa = empresaDe(usuarioId);
            if (empresa != null && empresa.equalsIgnoreCase(alquiler.getClienteNombre())) {
                return true;
            }
        }
        return "DOCTOR".equals(rol) && usuarioId.equals(alquiler.getDoctorId());
    }

    // ---------- Vínculo alquiler <-> cuenta ----------

    /**
     * Id de la cuenta aprobada (no administradora) con ese nombre exacto, o null si no hay
     * exactamente una. Con soloDoctor, la cuenta tiene que ser de un doctor.
     * Solo se usa cuando un administrador escribe el nombre, al aprobar una cuenta o al migrar
     * alquileres antiguos; nunca cuando una persona se cambia el nombre a sí misma.
     */
    public Long cuentaPorNombre(String nombre, boolean soloDoctor) {
        if (nombre == null || nombre.isBlank()) {
            return null;
        }
        List<Usuario> candidatos = usuarioRepository.findByNombreCompletoIgnoreCase(nombre.trim()).stream()
                .filter(u -> !u.isPendiente() && !u.isAdministrador())
                .filter(u -> !soloDoctor || Usuario.DOCTOR.equals(u.getRol()))
                .toList();
        return candidatos.size() == 1 ? candidatos.get(0).getId() : null;
    }

    /** Vincula a su cuenta los alquileres que aún no la tienen. Devuelve cuántos se vincularon. */
    @Transactional
    public int vincularSinCuenta() {
        int vinculados = 0;
        for (Alquiler a : alquilerRepository.findSinVincular()) {
            boolean cambio = false;
            if (a.getClienteId() == null) {
                Long id = cuentaPorNombre(a.getClienteNombre(), false);
                if (id != null) {
                    a.setClienteId(id);
                    cambio = true;
                }
            }
            if (a.getDoctorId() == null) {
                Long id = cuentaPorNombre(a.getDoctorNombre(), true);
                if (id != null) {
                    a.setDoctorId(id);
                    cambio = true;
                }
            }
            if (cambio) {
                alquilerRepository.save(a);
                vinculados++;
            }
        }
        return vinculados;
    }

    /** Solo los administradores editan o eliminan alquileres. */
    public boolean puedeModificar(Alquiler alquiler, String rol, String usuario) {
        return alquiler != null && "ADMIN".equals(rol);
    }

    /** Solicitan alquileres los administradores y los clientes. Los demás solo consultan. */
    public boolean puedeSolicitar(String rol) {
        return "ADMIN".equals(rol) || "CLIENTE".equals(rol);
    }

    private void exigirPermisoModificar(Alquiler alquiler, String rol, String usuario) {
        if (!puedeModificar(alquiler, rol, usuario)) {
            throw new IllegalStateException(
                    "Solo un administrador puede modificar o eliminar alquileres. Escríbenos si necesitas un cambio.");
        }
    }

    public Set<Long> equiposOcupadosHoy() {
        LocalDate hoy = LocalDate.now();
        return alquilerRepository.findByEstadoIn(Alquiler.OCUPAN).stream()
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
                                    LocalDate fechaFin,
                                    String doctorNombre,
                                    String paciente,
                                    String cedulaPaciente,
                                    Long clienteId) {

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
        // Si lo pide un cliente, el alquiler es de su cuenta; si lo crea un administrador, se busca por nombre.
        alquiler.setClienteId(clienteId != null ? clienteId : cuentaPorNombre(clienteNombre, false));
        alquiler.setClinicaHospital(clinicaHospital.trim());
        alquiler.setDoctorNombre(texto(doctorNombre, 120));
        alquiler.setDoctorId(cuentaPorNombre(alquiler.getDoctorNombre(), true));
        alquiler.setPaciente(texto(paciente, 120));
        alquiler.setCedulaPaciente(texto(cedulaPaciente, 30));
        alquiler.setFechaInicio(fechaInicio);
        alquiler.setFechaFin(fechaFin);
        // Lo que pide un cliente queda por confirmar; lo que crea la oficina ya está confirmado
        alquiler.setEstado(clienteId != null ? Alquiler.SOLICITADO : Alquiler.CONFIRMADO);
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
        factura.setNumeroFactura(String.format("CC-%05d", alquiler.getId()));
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
                                       String doctorNombre,
                                       String paciente,
                                       String cedulaPaciente,
                                       String rol,
                                       String usuario) {

        Alquiler alquiler = alquilerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Alquiler no encontrado: " + id));

        exigirPermisoModificar(alquiler, rol, usuario);
        if (alquiler.isCancelado()) {
            throw new IllegalStateException("El alquiler #" + id + " está cancelado y ya no se puede editar.");
        }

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

        // Si cambia el cliente o el doctor, se vuelve a buscar la cuenta a la que pertenece
        String clienteNuevo = cliente.trim();
        if (alquiler.getClienteId() == null || !clienteNuevo.equalsIgnoreCase(alquiler.getClienteNombre())) {
            alquiler.setClienteId(cuentaPorNombre(clienteNuevo, false));
        }
        String doctorNuevo = texto(doctorNombre, 120);
        String doctorAnterior = alquiler.getDoctorNombre();
        if (alquiler.getDoctorId() == null || doctorNuevo == null || !doctorNuevo.equalsIgnoreCase(doctorAnterior)) {
            alquiler.setDoctorId(cuentaPorNombre(doctorNuevo, true));
        }

        alquiler.setClienteNombre(clienteNuevo);
        alquiler.setClinicaHospital(clinicaHospital.trim());
        alquiler.setDoctorNombre(doctorNuevo);
        alquiler.setPaciente(texto(paciente, 120));
        alquiler.setCedulaPaciente(texto(cedulaPaciente, 30));
        alquiler.setFechaInicio(fechaInicio);
        if (!fechaFin.equals(alquiler.getFechaFin())) {
            alquiler.setRecordatorioEnviado(false);
        }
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

    // ---------- Estados: confirmar, entregar, devolver, cancelar ----------

    private Alquiler exigirAlquiler(Long id) {
        return alquilerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Alquiler no encontrado: " + id));
    }

    /** La oficina confirma una solicitud de un cliente. */
    @Transactional
    public Alquiler confirmar(Long id) {
        Alquiler a = exigirAlquiler(id);
        if (!a.isSolicitado()) {
            throw new IllegalStateException("El alquiler #" + id + " no está por confirmar.");
        }
        a.setEstado(Alquiler.CONFIRMADO);
        return alquilerRepository.save(a);
    }

    /** Logística: confirmado → entregado → devuelto. */
    @Transactional
    public Alquiler moverLogistica(Long id, String nuevo) {
        Alquiler a = exigirAlquiler(id);
        String actual = a.getEstado() == null ? Alquiler.CONFIRMADO : a.getEstado();
        if (Alquiler.ENTREGADO.equals(nuevo) && Alquiler.CONFIRMADO.equals(actual)) {
            a.setEntregadoEn(java.time.LocalDateTime.now());
        } else if (Alquiler.DEVUELTO.equals(nuevo) && Alquiler.ENTREGADO.equals(actual)) {
            a.setDevueltoEn(java.time.LocalDateTime.now());
        } else if (Alquiler.CONFIRMADO.equals(nuevo) && Alquiler.ENTREGADO.equals(actual)) {
            a.setEntregadoEn(null);   // deshacer una entrega marcada por error
        } else {
            throw new IllegalStateException("No se puede pasar de «" + a.getEstadoNombre() + "» a ese estado.");
        }
        a.setEstado(nuevo);
        return alquilerRepository.save(a);
    }

    /**
     * Cancela sin borrar: el alquiler queda guardado como «Cancelado», con su motivo, y su cuenta de cobro
     * queda anulada. La oficina cancela cualquiera que no se haya devuelto; un cliente, solo los suyos
     * mientras estén por confirmar.
     */
    @Transactional
    public Alquiler cancelar(Long id, String motivo, boolean oficina, Long usuarioId) {
        Alquiler a = exigirAlquiler(id);
        if (a.isCancelado() || Alquiler.DEVUELTO.equals(a.getEstado())) {
            throw new IllegalStateException("El alquiler #" + id + " ya está " + a.getEstadoNombre().toLowerCase() + ".");
        }
        if (!oficina) {
            boolean suyo = usuarioId != null && usuarioId.equals(a.getClienteId());
            if (!suyo || !a.isSolicitado()) {
                throw new IllegalStateException("Solo puedes cancelar tus solicitudes que aún no se han confirmado. "
                        + "Para cancelar un alquiler confirmado, comunícate con Health Biomedic.");
            }
        }
        String m = texto(motivo, 300);
        if (m == null) {
            throw new IllegalArgumentException("Escribe el motivo de la cancelación.");
        }
        a.setEstado(Alquiler.CANCELADO);
        a.setMotivoCancelacion(m);
        Factura f = facturaRepository.findByAlquilerId(id);
        if (f != null && !f.isPagada()) {
            f.setEstadoPago(Factura.ANULADA);
            facturaRepository.save(f);
        }
        return alquilerRepository.save(a);
    }

    // ---------- Facturas y remisiones (por id de alquiler; null si no existe) ----------
    public Factura buscarFactura(Long alquilerId) {
        return facturaRepository.findByAlquilerId(alquilerId);
    }

    public Remision buscarRemision(Long alquilerId) {
        return remisionRepository.findByAlquilerId(alquilerId);
    }

    /** Marca la cuenta de cobro de un alquiler como pagada o pendiente. */
    @Transactional
    public Factura marcarPago(Long alquilerId, boolean pagada) {
        Factura f = facturaRepository.findByAlquilerId(alquilerId);
        if (f == null) {
            throw new IllegalArgumentException("Ese alquiler no tiene cuenta de cobro.");
        }
        if (f.isAnulada()) {
            throw new IllegalStateException("La cuenta de cobro está anulada porque el alquiler se canceló.");
        }
        f.setEstadoPago(pagada ? Factura.PAGADA : Factura.PENDIENTE);
        f.setFechaPago(pagada ? LocalDate.now() : null);
        return facturaRepository.save(f);
    }

    /** Cuentas de cobro indexadas por id de alquiler. */
    public java.util.Map<Long, Factura> facturasPorAlquiler() {
        java.util.Map<Long, Factura> m = new java.util.HashMap<>();
        for (Factura f : facturaRepository.findAll()) {
            if (f.getAlquiler() != null) {
                m.put(f.getAlquiler().getId(), f);
            }
        }
        return m;
    }

    /** Cuentas de cobro solo de los alquileres indicados (para las pantallas de cliente y doctor). */
    public java.util.Map<Long, Factura> facturasDe(java.util.Collection<Alquiler> alquileres) {
        java.util.Map<Long, Factura> m = new java.util.HashMap<>();
        if (alquileres.isEmpty()) {
            return m;
        }
        List<Long> ids = alquileres.stream().map(Alquiler::getId).toList();
        for (Factura f : facturaRepository.findByAlquilerIdIn(ids)) {
            m.put(f.getAlquiler().getId(), f);
        }
        return m;
    }

    /** Cuentas de cobro vigentes (sin las anuladas por cancelación). */
    public List<Factura> listarFacturas() {
        return facturaRepository.findAll().stream().filter(f -> !f.isAnulada()).toList();
    }

    /** Suma de las cuentas de cobro marcadas como pagadas (con IVA). */
    public Double totalCobrado() {
        return facturaRepository.totalPagado();
    }

    public Double totalFacturado() {
        return facturaRepository.findAll().stream()
                .map(Factura::getTotalPagar)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .sum();
    }

    // ---------- Utilidades ----------
    private static String texto(String valor, int max) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.trim();
        return v.length() > max ? v.substring(0, max) : v;
    }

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
            throw new IllegalArgumentException("Indica el nombre del cliente o solicitante.");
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
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
        return "Alquiler del " + inicio.format(f) + " al " + fin.format(f) + ". Equipos entregados en perfecto estado operativo.";
    }
}