package com.healthbiomedic.remisiones.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.healthbiomedic.remisiones.model.Alquiler;

public interface AlquilerRepository extends JpaRepository<Alquiler, Long> {

    List<Alquiler> findByEstado(String estado);

    List<Alquiler> findByEstadoIn(java.util.Collection<String> estados);

    /** Alquileres a nombre de una empresa (para las cuentas de cliente vinculadas a ella). */
    List<Alquiler> findByClienteNombreIgnoreCase(String clienteNombre);

    /** Alquileres de una cuenta, como cliente o como médico asignado. */
    @Query("SELECT a FROM Alquiler a WHERE a.clienteId = :id OR a.doctorId = :id ORDER BY a.id DESC")
    List<Alquiler> findDeCuenta(@Param("id") Long usuarioId);

    List<Alquiler> findByClienteId(Long clienteId);

    List<Alquiler> findByDoctorId(Long doctorId);

    /** Alquileres que todavía no están vinculados a una cuenta (cliente o médico). */
    @Query("SELECT a FROM Alquiler a WHERE a.clienteId IS NULL OR (a.doctorId IS NULL AND a.doctorNombre IS NOT NULL)")
    List<Alquiler> findSinVincular();

    /** ¿El nombre figura en algún alquiler como cliente o médico de OTRA cuenta (o de ninguna)? */
    @Query("SELECT COUNT(a) > 0 FROM Alquiler a WHERE "
            + "(LOWER(a.clienteNombre) = LOWER(:nombre) AND (a.clienteId IS NULL OR a.clienteId <> :id)) OR "
            + "(LOWER(a.doctorNombre) = LOWER(:nombre) AND (a.doctorId IS NULL OR a.doctorId <> :id))")
    boolean nombreUsadoPorOtro(@Param("nombre") String nombre, @Param("id") Long usuarioId);

    /** ¿Algún alquiler usa este equipo? */
    @Query("SELECT COUNT(a) > 0 FROM Alquiler a JOIN a.items i WHERE i.equipo.id = :equipoId")
    boolean existeConEquipo(@Param("equipoId") Long equipoId);

    @Query("SELECT COUNT(a) > 0 FROM Alquiler a JOIN a.items i "
            + "WHERE i.equipo.id = :equipoId AND a.estado IN ('SOLICITADO', 'ACTIVO', 'ENTREGADO') "
            + "AND a.fechaInicio <= :fin AND a.fechaFin >= :inicio")
    boolean existeCruce(@Param("equipoId") Long equipoId,
                        @Param("inicio") LocalDate inicio,
                        @Param("fin") LocalDate fin);

    /** Igual que existeCruce, pero ignora el alquiler que se está editando. */
    @Query("SELECT COUNT(a) > 0 FROM Alquiler a JOIN a.items i "
            + "WHERE i.equipo.id = :equipoId AND a.estado IN ('SOLICITADO', 'ACTIVO', 'ENTREGADO') AND a.id <> :excluirId "
            + "AND a.fechaInicio <= :fin AND a.fechaFin >= :inicio")
    boolean existeCruceExcluyendo(@Param("equipoId") Long equipoId,
                                  @Param("inicio") LocalDate inicio,
                                  @Param("fin") LocalDate fin,
                                  @Param("excluirId") Long excluirId);
}