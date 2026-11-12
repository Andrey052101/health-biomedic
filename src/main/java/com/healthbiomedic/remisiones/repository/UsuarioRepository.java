package com.healthbiomedic.remisiones.repository;

import com.healthbiomedic.remisiones.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Usuario findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByNombreCompletoIgnoreCase(String nombreCompleto);
}