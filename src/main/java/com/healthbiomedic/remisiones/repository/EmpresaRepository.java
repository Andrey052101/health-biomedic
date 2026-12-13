package com.healthbiomedic.remisiones.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.healthbiomedic.remisiones.model.Empresa;

public interface EmpresaRepository extends JpaRepository<Empresa, Long> {

    /** Datos de los clientes sin cargar los logos (más liviano para las listas). */
    interface Resumen {
        Long getId();
        String getNombre();
        String getNit();
        String getDireccion();
        String getCiudad();
        String getTelefono();
        String getEmail();
        String getClinica();
        String getLogoTipo();

        default boolean isTieneLogo() {
            return getLogoTipo() != null;
        }
    }

    List<Resumen> findByOrderByNombreAsc();
}
