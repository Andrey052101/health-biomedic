package com.healthbiomedic.remisiones.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.healthbiomedic.remisiones.model.Remision;

public interface RemisionRepository extends JpaRepository<Remision, Long> {

    Remision findByAlquilerId(Long alquilerId);
}