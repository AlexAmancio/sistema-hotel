package com.example.sistemahotel.repositories;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.sistemahotel.modelos.AuditoriaEvento;

public interface IAuditoriaEventoRepository
        extends JpaRepository<AuditoriaEvento, Long>, JpaSpecificationExecutor<AuditoriaEvento> {
    long countByFechaGreaterThanEqual(LocalDateTime desde);

    long countByFechaGreaterThanEqualAndAccion(LocalDateTime desde, String accion);

    @Query("select count(distinct e.usuario) from AuditoriaEvento e where e.fecha >= :desde")
    long contarOperadoresDesde(@Param("desde") LocalDateTime desde);
}
