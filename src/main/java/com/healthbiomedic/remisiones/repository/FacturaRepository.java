package com.healthbiomedic.remisiones.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.healthbiomedic.remisiones.model.Factura;

public interface FacturaRepository extends JpaRepository<Factura, Long> {

    Factura findByAlquilerId(Long alquilerId);
}