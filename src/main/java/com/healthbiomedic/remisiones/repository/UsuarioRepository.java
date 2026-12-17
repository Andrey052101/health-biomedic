package com.healthbiomedic.remisiones.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.healthbiomedic.remisiones.model.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Usuario findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByNombreCompletoIgnoreCase(String nombreCompleto);

    boolean existsByNombreCompletoIgnoreCaseAndIdNot(String nombreCompleto, Long id);

    boolean existsByRol(String rol);

    long countByRolAndEstado(String rol, String estado);

    List<Usuario> findByRol(String rol);

    List<Usuario> findByNombreCompletoIgnoreCase(String nombreCompleto);

    Usuario findByGoogleId(String googleId);

    List<Usuario> findByEmailIgnoreCase(String email);
}
