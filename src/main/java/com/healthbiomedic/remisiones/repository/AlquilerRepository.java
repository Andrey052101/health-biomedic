package com.healthbiomedic.remisiones.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.healthbiomedic.remisiones.model.Alquiler;

public interface AlquilerRepository extends JpaRepository<Alquiler, Long> {

    List<Alquiler> findByEstado(String estado);

    /** ¿Algún alquiler usa este equipo? */
    @Query("SELECT COUNT(a) > 0 FROM Alquiler a JOIN a.items i WHERE i.equipo.id = :equipoId")
    boolean existeConEquipo(@Param("equipoId") Long equipoId);

    @Query("SELECT COUNT(a) > 0 FROM Alquiler a JOIN a.items i "
            + "WHERE i.equipo.id = :equipoId AND a.estado = 'ACTIVO' "
            + "AND a.fechaInicio <= :fin AND a.fechaFin >= :inicio")
    boolean existeCruce(@Param("equipoId") Long equipoId,
                        @Param("inicio") LocalDate inicio,
                        @Param("fin") LocalDate fin);

    /** Igual que existeCruce, pero ignora el alquiler que se está editando. */
    @Query("SELECT COUNT(a) > 0 FROM Alquiler a JOIN a.items i "
            + "WHERE i.equipo.id = :equipoId AND a.estado = 'ACTIVO' AND a.id <> :excluirId "
            + "AND a.fechaInicio <= :fin AND a.fechaFin >= :inicio")
    boolean existeCruceExcluyendo(@Param("equipoId") Long equipoId,
                                  @Param("inicio") LocalDate inicio,
                                  @Param("fin") LocalDate fin,
                                  @Param("excluirId") Long excluirId);
}