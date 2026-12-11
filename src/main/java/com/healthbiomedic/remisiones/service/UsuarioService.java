package com.healthbiomedic.remisiones.service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.AlquilerRepository;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;

/**
 * Reglas de la sección "Usuarios":
 * - Solo los administradores (ADMIN y SUPERADMIN) entran a la sección.
 * - Nadie se puede cambiar el rol ni desactivar a sí mismo.
 * - El SUPERADMIN no se puede modificar desde aquí.
 * - Solo el SUPERADMIN da o quita el rol de administrador y gestiona a otros administradores.
 * - Un ADMIN gestiona Doctores y Clientes.
 */
@Service
public class UsuarioService {

    public static final int MIN_CLAVE = 8;

    private final UsuarioRepository usuarios;
    private final AlquilerRepository alquileres;
    private final PasswordEncoder encoder;

    public UsuarioService(UsuarioRepository usuarios, AlquilerRepository alquileres, PasswordEncoder encoder) {
        this.usuarios = usuarios;
        this.alquileres = alquileres;
        this.encoder = encoder;
    }

    /** Pendientes primero, luego por rol y nombre. */
    public List<Usuario> listar() {
        return usuarios.findAll().stream()
                .sorted(Comparator.comparing((Usuario u) -> !u.isPendiente())
                        .thenComparing(u -> ordenRol(u.getRol()))
                        .thenComparing(u -> u.getNombreCompleto() == null ? "" : u.getNombreCompleto().toLowerCase()))
                .toList();
    }

    public Usuario buscar(Long id) {
        return id == null ? null : usuarios.findById(id).orElse(null);
    }

    private static int ordenRol(String rol) {
        if (rol == null) {
            return 9;
        }
        return switch (rol) {
            case Usuario.SUPERADMIN -> 0;
            case Usuario.ADMIN -> 1;
            case Usuario.CLIENTE -> 2;
            default -> 3;
        };
    }

    // ---------------------------------------------------------------- permisos

    /** ¿Puede "actor" gestionar (editar, activar, cambiar clave) a "objetivo"? */
    public boolean puedeGestionar(Usuario actor, Usuario objetivo) {
        if (actor == null || objetivo == null || !actor.isAdministrador()) {
            return false;
        }
        if (actor.getId().equals(objetivo.getId()) || objetivo.isSuperAdmin()) {
            return false;
        }
        if (Usuario.ADMIN.equals(objetivo.getRol())) {
            return actor.isSuperAdmin();
        }
        return true;
    }

    private void exigir(Usuario actor, Usuario objetivo) {
        if (objetivo == null) {
            throw new IllegalArgumentException("El usuario no existe.");
        }
        if (!puedeGestionar(actor, objetivo)) {
            throw new IllegalStateException("No tienes permiso para modificar a este usuario.");
        }
    }

    private String rolValido(Usuario actor, String rol) {
        if (Usuario.DOCTOR.equals(rol) || Usuario.CLIENTE.equals(rol)) {
            return rol;
        }
        if (Usuario.ADMIN.equals(rol)) {
            if (!actor.isSuperAdmin()) {
                throw new IllegalStateException("Solo el super admin puede nombrar administradores.");
            }
            return rol;
        }
        throw new IllegalArgumentException("Rol no válido.");
    }

    // ---------------------------------------------------------------- acciones

    @Transactional
    public Usuario crear(Usuario actor, String nombre, String username, String clave, String rol,
                         String documento, String email, String telefono) {
        if (actor == null || !actor.isAdministrador()) {
            throw new IllegalStateException("No tienes permiso para crear usuarios.");
        }
        validarNombreYUsuario(nombre, username, null);
        validarClave(clave);

        Usuario u = new Usuario();
        u.setNombreCompleto(nombre.trim());
        u.setUsername(username.trim());
        u.setPassword(encoder.encode(clave));
        u.setRol(rolValido(actor, rol));
        u.setEstado(Usuario.ACTIVO);
        u.setDocumento(limpiar(documento, 30));
        u.setEmail(limpiar(email, 120));
        u.setTelefono(limpiar(telefono, 30));
        u.setFechaRegistro(LocalDateTime.now());
        return usuarios.save(u);
    }

    @Transactional
    public void aprobar(Usuario actor, Long id, String rol) {
        Usuario u = buscar(id);
        exigir(actor, u);
        u.setRol(rolValido(actor, rol == null || rol.isBlank() ? u.getRol() : rol));
        u.setEstado(Usuario.ACTIVO);
        usuarios.save(u);
    }

    /** Borra una solicitud que nunca fue aprobada. Las cuentas que ya entraron solo se desactivan. */
    @Transactional
    public void rechazar(Usuario actor, Long id) {
        Usuario u = buscar(id);
        exigir(actor, u);
        if (!u.isPendiente()) {
            throw new IllegalStateException("Solo se pueden rechazar solicitudes pendientes. Desactiva la cuenta en su lugar.");
        }
        usuarios.delete(u);
    }

    @Transactional
    public void cambiarRol(Usuario actor, Long id, String rol) {
        Usuario u = buscar(id);
        exigir(actor, u);
        u.setRol(rolValido(actor, rol));
        usuarios.save(u);
    }

    @Transactional
    public void cambiarEstado(Usuario actor, Long id, boolean activo) {
        Usuario u = buscar(id);
        exigir(actor, u);
        u.setEstado(activo ? Usuario.ACTIVO : Usuario.INACTIVO);
        usuarios.save(u);
    }

    @Transactional
    public void restablecerClave(Usuario actor, Long id, String clave) {
        Usuario u = buscar(id);
        exigir(actor, u);
        validarClave(clave);
        u.setPassword(encoder.encode(clave));
        usuarios.save(u);
    }

    /** Un administrador edita los datos de otra persona. */
    @Transactional
    public void editarDatos(Usuario actor, Long id, String nombre, String documento, String email, String telefono) {
        Usuario u = buscar(id);
        exigir(actor, u);
        actualizarDatos(u, nombre, documento, email, telefono);
    }

    /** Cada persona edita sus propios datos desde su perfil. */
    @Transactional
    public Usuario editarPerfil(Usuario yo, String nombre, String documento, String email, String telefono) {
        if (yo == null) {
            throw new IllegalStateException("Inicia sesión de nuevo.");
        }
        actualizarDatos(yo, nombre, documento, email, telefono);
        return yo;
    }

    @Transactional
    public void cambiarMiClave(Usuario yo, String actual, String nueva, String confirmar) {
        if (yo == null || !encoder.matches(actual, yo.getPassword())) {
            throw new IllegalArgumentException("La contraseña actual no es correcta.");
        }
        if (!nueva.equals(confirmar)) {
            throw new IllegalArgumentException("Las contraseñas nuevas no coinciden.");
        }
        validarClave(nueva);
        yo.setPassword(encoder.encode(nueva));
        usuarios.save(yo);
    }

    // ---------------------------------------------------------------- ayudas

    /**
     * Cambia los datos. Si cambia el nombre, también se actualiza en sus alquileres,
     * porque los alquileres se asocian a la persona por su nombre completo.
     */
    private void actualizarDatos(Usuario u, String nombre, String documento, String email, String telefono) {
        String anterior = u.getNombreCompleto();
        String nuevo = nombre == null ? anterior : nombre.trim();

        if (nuevo == null || nuevo.isEmpty()) {
            throw new IllegalArgumentException("El nombre es obligatorio.");
        }
        if (!nuevo.equalsIgnoreCase(anterior)) {
            validarNombreYUsuario(nuevo, null, u.getId());
            for (Alquiler a : alquileres.findAll()) {
                if (anterior != null && anterior.equalsIgnoreCase(a.getClienteNombre())) {
                    a.setClienteNombre(nuevo);
                    alquileres.save(a);
                }
            }
        }
        u.setNombreCompleto(nuevo);
        u.setDocumento(limpiar(documento, 30));
        u.setEmail(limpiar(email, 120));
        u.setTelefono(limpiar(telefono, 30));
        usuarios.save(u);
    }

    private void validarNombreYUsuario(String nombre, String username, Long idPropio) {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre es obligatorio.");
        }
        if (nombre.trim().length() > 120) {
            throw new IllegalArgumentException("El nombre es demasiado largo.");
        }
        boolean nombreRepetido = usuarios.findAll().stream()
                .anyMatch(x -> !x.getId().equals(idPropio)
                        && nombre.trim().equalsIgnoreCase(x.getNombreCompleto()));
        if (nombreRepetido) {
            throw new IllegalArgumentException("Ya existe una cuenta con ese nombre.");
        }
        if (username != null) {
            if (username.isBlank() || username.trim().length() > 40) {
                throw new IllegalArgumentException("El usuario es obligatorio (máximo 40 caracteres).");
            }
            if (usuarios.existsByUsername(username.trim())) {
                throw new IllegalArgumentException("Ese nombre de usuario ya existe.");
            }
        }
    }

    private void validarClave(String clave) {
        if (clave == null || clave.length() < MIN_CLAVE) {
            throw new IllegalArgumentException("La contraseña debe tener al menos " + MIN_CLAVE + " caracteres.");
        }
    }

    private static String limpiar(String valor, int max) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.trim();
        return v.length() > max ? v.substring(0, max) : v;
    }
}
