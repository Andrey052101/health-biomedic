package com.healthbiomedic.remisiones.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.healthbiomedic.remisiones.model.TokenRecuperacion;

public interface TokenRecuperacionRepository extends JpaRepository<TokenRecuperacion, Long> {

    TokenRecuperacion findByTokenHash(String tokenHash);

    List<TokenRecuperacion> findByUsuarioIdAndUsadoFalse(Long usuarioId);
}
