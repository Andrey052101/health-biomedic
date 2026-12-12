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
 */
@Controller
public class PdfController {

    private final AlquilerService service;
    private final PdfService pdf;

    public PdfController(AlquilerService service, PdfService pdf) {
        this.service = service;
        this.pdf = pdf;
    }

    // ---------------------------------------------------------------- endpoints

    @GetMapping("/remision/{id}")
    public ResponseEntity<byte[]> remision(@PathVariable Long id,
                                           @RequestParam(defaultValue = "false") boolean descargar,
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

        return respuesta(pdf.remisionPdf(a, r, service.buscarFactura(id)), r.getCodigoRemision(), descargar);
    }

    @GetMapping("/factura/{id}")
    public ResponseEntity<byte[]> factura(@PathVariable Long id,
                                          @RequestParam(defaultValue = "false") boolean descargar,
                                          HttpSession s) throws Exception {

        Alquiler a = service.buscarAlquiler(id);
        if (a == null) {
            return ResponseEntity.notFound().build();
        }
        if (!service.puedeVer(a, (String) s.getAttribute("rol"), (Long) s.getAttribute("usuarioId"))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Factura f = service.buscarFactura(id);
        if (f == null) {
            return ResponseEntity.notFound().build();
        }

        return respuesta(pdf.facturaPdf(a, f, service.buscarRemision(id)), f.getNumeroCobro(), descargar);
    }

    private ResponseEntity<byte[]> respuesta(byte[] pdf, String nombre, boolean descargar) {
        String modo = descargar ? "attachment" : "inline";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, modo + "; filename=\"" + nombre + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
