package com.healthbiomedic.remisiones.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.Factura;
import com.healthbiomedic.remisiones.model.Remision;
import com.healthbiomedic.remisiones.service.AlquilerService;
import com.healthbiomedic.remisiones.service.PdfService;

import jakarta.servlet.http.HttpSession;

/**
 * Remisión y cuenta de cobro en PDF (el documento lo arma PdfService).
 *   /remision/{id}                      -> se abre en el navegador (ver / imprimir)
 *   /remision/{id}?descargar=true       -> se descarga el archivo
 * Lo mismo para /factura/{id}. Solo quien puede ver el alquiler puede ver sus documentos.
 * Opcionales: empresa={id de un cliente} (solo administradores: sale con su nombre y logo)
 * y, en la remisión, precios=false (sin valores).
 */
@Controller
public class PdfController {

    private final AlquilerService service;
    private final PdfService pdf;
    private final com.healthbiomedic.remisiones.service.EmpresaService clientes;

    public PdfController(AlquilerService service, PdfService pdf,
                         com.healthbiomedic.remisiones.service.EmpresaService clientes) {
        this.service = service;
        this.pdf = pdf;
        this.clientes = clientes;
    }

    /**
     * A nombre de quién sale el documento. Solo un administrador puede escoger un cliente tercerizado;
     * para los demás (o si no se escoge) sale a nombre de Health Biomedic.
     */
    private PdfService.Emisor emisor(Long empresa, HttpSession s) {
        if (empresa != null && com.healthbiomedic.remisiones.config.Permisos.de(s).isDocsOtraEmpresa()) {
            com.healthbiomedic.remisiones.model.Empresa e = clientes.buscar(empresa);
            if (e != null) {
                return pdf.de(e);
            }
        }
        return pdf.propia();
    }

    // ---------------------------------------------------------------- endpoints

    @GetMapping("/remision/{id}")
    public ResponseEntity<byte[]> remision(@PathVariable Long id,
                                           @RequestParam(defaultValue = "false") boolean descargar,
                                           @RequestParam(required = false) Long empresa,
                                           @RequestParam(defaultValue = "true") boolean precios,
                                           HttpSession s) throws Exception {

        Alquiler a = service.buscarAlquiler(id);
        if (a == null) {
            return ResponseEntity.notFound().build();
        }
        if (!service.puedeVer(a, (String) s.getAttribute("rol"), (Long) s.getAttribute("usuarioId"))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Remision r = service.buscarRemision(id);
        if (r == null) {
            return ResponseEntity.notFound().build();
        }

        // Doctor y logística nunca ven precios; logística tampoco la cédula ni la EPS del paciente
        com.healthbiomedic.remisiones.config.Permisos p = com.healthbiomedic.remisiones.config.Permisos.de(s);
        return respuesta(pdf.remisionPdf(a, r, service.buscarFactura(id), emisor(empresa, s),
                        precios && p.isVerPlata(), p.isVerCedula()),
                r.getCodigoRemision(), descargar);
    }

    @GetMapping("/factura/{id}")
    public ResponseEntity<byte[]> factura(@PathVariable Long id,
                                          @RequestParam(defaultValue = "false") boolean descargar,
                                          @RequestParam(required = false) Long empresa,
                                          HttpSession s) throws Exception {

        Alquiler a = service.buscarAlquiler(id);
        if (a == null) {
            return ResponseEntity.notFound().build();
        }
        if (!service.puedeVer(a, (String) s.getAttribute("rol"), (Long) s.getAttribute("usuarioId"))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        if (!com.healthbiomedic.remisiones.config.Permisos.de(s).isVerPlata()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        Factura f = service.buscarFactura(id);
        if (f == null) {
            return ResponseEntity.notFound().build();
        }

        return respuesta(pdf.facturaPdf(a, f, service.buscarRemision(id), emisor(empresa, s)), f.getNumeroCobro(), descargar);
    }

    private ResponseEntity<byte[]> respuesta(byte[] pdf, String nombre, boolean descargar) {
        String modo = descargar ? "attachment" : "inline";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, modo + "; filename=\"" + nombre + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
