package com.healthbiomedic.remisiones.service;

import java.io.IOException;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.healthbiomedic.remisiones.model.Empresa;
import com.healthbiomedic.remisiones.repository.EmpresaRepository;

/** Clientes guardados (datos para alquilar y, si son tercerizados, su logo para los documentos). */
@Service
public class EmpresaService {

    static final long MAX_LOGO = 1024 * 1024;

    private final EmpresaRepository empresas;

    public EmpresaService(EmpresaRepository empresas) {
        this.empresas = empresas;
    }

    public List<EmpresaRepository.Resumen> listar() {
        return empresas.findByOrderByNombreAsc();
    }

    public Empresa buscar(Long id) {
        return id == null ? null : empresas.findById(id).orElse(null);
    }

    @Transactional
    public Empresa guardar(Long id, String nombre, String nit, String direccion, String ciudad,
                           String telefono, String email, String clinica, MultipartFile logo, boolean quitarLogo) throws IOException {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("La razón social o nombre del cliente es obligatorio.");
        }
        Empresa e = id == null ? new Empresa()
                : empresas.findById(id).orElseThrow(() -> new IllegalArgumentException("Cliente no encontrado."));
        e.setNombre(corto(nombre, 120));
        e.setNit(corto(nit, 30));
        e.setDireccion(corto(direccion, 160));
        e.setCiudad(corto(ciudad, 60));
        e.setTelefono(corto(telefono, 40));
        e.setEmail(corto(email, 120));
        e.setClinica(corto(clinica, 160));
        if (quitarLogo) {
            e.setLogo(null);
            e.setLogoTipo(null);
        }
        if (logo != null && !logo.isEmpty()) {
            byte[] datos = logo.getBytes();
            String tipo = tipoImagen(datos);
            if (tipo == null) {
                throw new IllegalArgumentException("El logo debe ser una imagen PNG o JPG.");
            }
            if (datos.length > MAX_LOGO) {
                throw new IllegalArgumentException("El logo no puede pesar más de 1 MB.");
            }
            e.setLogo(datos);
            e.setLogoTipo(tipo);
        }
        return empresas.save(e);
    }

    @Transactional
    public void eliminar(Long id) {
        empresas.deleteById(id);
    }

    /** Reconoce PNG y JPG por sus primeros bytes (no por el nombre del archivo). */
    static String tipoImagen(byte[] b) {
        if (b == null || b.length < 4) {
            return null;
        }
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        return null;
    }

    private static String corto(String s, int max) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
