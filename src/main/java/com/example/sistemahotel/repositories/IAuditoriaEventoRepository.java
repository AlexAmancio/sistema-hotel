package com.example.sistemahotel.repositories;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.sistemahotel.modelos.AuditoriaEvento;

public interface IAuditoriaEventoRepository
        extends JpaRepository<AuditoriaEvento, Long>, JpaSpecificationExecutor<AuditoriaEvento> {
    long countByFechaGreaterThanEqualAndFechaLessThan(LocalDateTime desde, LocalDateTime hasta);

    long countByFechaGreaterThanEqualAndFechaLessThanAndAccion(LocalDateTime desde, LocalDateTime hasta, String accion);

    @Query("""
        select count(distinct e.usuario) from AuditoriaEvento e
        where e.fecha >= :desde and e.fecha < :hasta
        """)
    long contarOperadores(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

    @Query("""
        select e.usuario as usuario, count(e.id) as total from AuditoriaEvento e
        where e.fecha >= :desde and e.fecha < :hasta
        group by e.usuario
        order by count(e.id) desc, e.usuario asc
        """)
    List<ActividadOperador> resumirOperadores(@Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta);

    interface ActividadOperador {
        String getUsuario();
        long getTotal();
    }
}
