package com.healthbiomedic.remisiones.repository;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.healthbiomedic.remisiones.model.HistorialCambio;

public interface HistorialCambioRepository extends JpaRepository<HistorialCambio, Long> {
    List<HistorialCambio> findAllByOrderByFechaDescIdDesc(Pageable pagina);
    List<HistorialCambio> findByAlquilerIdOrderByFechaDescIdDesc(Long alquilerId);
    List<HistorialCambio> findByAccionOrderByFechaDescIdDesc(String accion);
    java.util.List<com.healthbiomedic.remisiones.model.HistorialCambio> findByAccionInOrderByFechaDescIdDesc(java.util.Collection<String> acciones);

    boolean existsByAccionStartingWith(String prefijo);
}
