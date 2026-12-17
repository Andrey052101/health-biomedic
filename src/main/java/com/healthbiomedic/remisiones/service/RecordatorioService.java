package com.healthbiomedic.remisiones.service;

import static com.healthbiomedic.remisiones.service.CorreoService.esc;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.healthbiomedic.remisiones.model.Alquiler;
import com.healthbiomedic.remisiones.model.Usuario;
import com.healthbiomedic.remisiones.repository.AlquilerRepository;
import com.healthbiomedic.remisiones.repository.UsuarioRepository;

/**
 * Recordatorio de devolución: el día antes de la fecha de fin, avisa por correo al cliente,
 * al doctor (si tiene cuenta) y a Health Biomedic. Cada alquiler se avisa una sola vez.
 */
@Service
public class RecordatorioService {

    private static final Logger log = LoggerFactory.getLogger(RecordatorioService.class);
    private static final DateTimeFormatter F = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final AlquilerRepository alquileres;
    private final UsuarioRepository usuarios;
    private final CorreoService correo;
    private final String correoEmpresa;
    private final boolean activo;

    public RecordatorioService(AlquilerRepository alquileres, UsuarioRepository usuarios, CorreoService correo,
                               @Value("${empresa.email:}") String correoEmpresa,
                               @Value("${app.recordatorio.activo:true}") boolean activo) {
        this.alquileres = alquileres;
        this.usuarios = usuarios;
        this.correo = correo;
        this.correoEmpresa = correoEmpresa;
        this.activo = activo;
    }

    @Scheduled(cron = "${app.recordatorio.cron:0 0 8 * * *}")
    public void programado() {
        enviarPendientes();
    }

    /** Si la app arranca después de las 8:00, revisa de una vez (por si estuvo apagada a esa hora). */
    @EventListener(ApplicationReadyEvent.class)
    public void alIniciar() {
        if (LocalTime.now().isAfter(LocalTime.of(8, 0))) {
            enviarPendientes();
        }
    }

    public synchronized int enviarPendientes() {
        if (!activo) {
            return 0;
        }
        if (!correo.configurado()) {
            log.info("Recordatorios de devolución: el correo no está configurado, no se envían.");
            return 0;
        }
        LocalDate manana = LocalDate.now().plusDays(1);
        int enviados = 0;
        for (Alquiler a : alquileres.findByEstadoIn(java.util.List.of(Alquiler.CONFIRMADO, Alquiler.ENTREGADO))) {
            if (a.isRecordatorioEnviado() || a.getFechaFin() == null || !a.getFechaFin().equals(manana)) {
                continue;
            }
            enviar(a);
            a.setRecordatorioEnviado(true);
            alquileres.save(a);
            enviados++;
        }
        if (enviados > 0) {
            log.info("Recordatorios de devolución enviados: {}", enviados);
        }
        return enviados;
    }

    private void enviar(Alquiler a) {
        Set<String> destinos = new LinkedHashSet<>();
        agregar(destinos, a.getClienteNombre());
        agregar(destinos, a.getDoctorNombre());
        if (!correoEmpresa.isBlank()) {
            destinos.add(correoEmpresa.trim().toLowerCase());
        }
        String fin = a.getFechaFin().format(F);
        String html = """
                <p>Te recordamos que <b>mañana, %s</b>, termina el alquiler <b>#%d</b> y los equipos deben devolverse:</p>
                <p style="background:#f2f7f5;border-radius:8px;padding:10px 14px"><b>%s</b><br>
                <span style="color:#52665d">%s · %s</span></p>
                <p>Si necesitas más días, comunícate con Health Biomedic hoy para ampliar el alquiler.</p>
                """.formatted(fin, a.getId(), esc(a.getNombresEquipos()), esc(a.getClienteNombre()),
                esc(a.getClinicaHospital()));
        String texto = "Mañana " + fin + " termina el alquiler #" + a.getId() + " (" + a.getNombresEquipos()
                + "). Si necesitas más días, comunícate con Health Biomedic.";
        for (String para : destinos) {
            correo.enviar(para, "Recordatorio: devolución de equipos mañana (" + fin + ")", texto, html,
                    "Ver mis alquileres", correo.url("/alquileres"));
        }
    }

    private void agregar(Set<String> destinos, String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return;
        }
        for (Usuario u : usuarios.findByNombreCompletoIgnoreCase(nombre.trim())) {
            if (u.isActivo() && u.getEmail() != null && !u.getEmail().isBlank()) {
                destinos.add(u.getEmail().trim().toLowerCase());
            }
        }
    }
}
