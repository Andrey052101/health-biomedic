package com.healthbiomedic.remisiones.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import com.healthbiomedic.remisiones.model.Factura;

public interface FacturaRepository extends JpaRepository<Factura, Long> {

    Factura findByAlquilerId(Long alquilerId);

    /** Cuentas de cobro de varios alquileres en una sola consulta. */
    List<Factura> findByAlquilerIdIn(java.util.Collection<Long> alquilerIds);

    /** Suma de lo cobrado (cuentas pagadas), calculada por la base de datos. */
    @org.springframework.data.jpa.repository.Query(
            "SELECT COALESCE(SUM(f.totalPagar), 0) FROM Factura f WHERE f.estadoPago = 'PAGADA'")
    Double totalPagado();
}