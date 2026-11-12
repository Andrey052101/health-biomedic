package com.healthbiomedic.remisiones.repository;

import com.healthbiomedic.remisiones.model.Equipo;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EquipoRepository extends JpaRepository<Equipo, Long> {

    boolean existsByCodigoSerial(String codigoSerial);

    boolean existsByCodigoSerialAndIdNot(String codigoSerial, Long id);
}