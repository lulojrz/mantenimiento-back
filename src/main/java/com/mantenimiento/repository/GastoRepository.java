package com.mantenimiento.repository;

import com.mantenimiento.model.Gasto;
import com.mantenimiento.model.enums.EstadoGasto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface GastoRepository extends JpaRepository<Gasto, Long> {

    // Detalle por ID cargando relaciones en 1 sola consulta (evita LazyInitializationException)
    @Query("SELECT g FROM Gasto g " +
            "JOIN FETCH g.congregacion " +
            "JOIN FETCH g.rubro " +
            "LEFT JOIN FETCH g.usuario " +
            "LEFT JOIN FETCH g.autorizadoPorUsuario " +
            "LEFT JOIN FETCH g.rechazadoPorUsuario " +
            "LEFT JOIN FETCH g.pagadoPorUsuario " +
            "WHERE g.id = :id")
    Optional<Gasto> findByIdConDetalles(@Param("id") Long id);

    // Buscador principal y de reportes: combina filtros opcionales, rango de fechas y usuario (para solicitantes)
    @Query("SELECT g FROM Gasto g " +
            "JOIN FETCH g.congregacion " +
            "JOIN FETCH g.rubro " +
            "LEFT JOIN FETCH g.usuario " +
            "WHERE (:estado IS NULL OR g.estado = :estado) " +
            "AND (:rubroId IS NULL OR g.rubro.id = :rubroId) " +
            "AND (:congregacionId IS NULL OR g.congregacion.id = :congregacionId) " +
            "AND (:usuarioId IS NULL OR g.usuario.id = :usuarioId) " +
            "AND (:fechaDesde IS NULL OR g.fechaGasto >= :fechaDesde) " +
            "AND (:fechaHasta IS NULL OR g.fechaGasto <= :fechaHasta) " +
            "ORDER BY g.fechaGasto DESC, g.id DESC")
     List<Gasto> buscarGastosFiltrados(
            @Param("estado") EstadoGasto estado,
            @Param("rubroId") Long rubroId,
            @Param("congregacionId") Long congregacionId,
            @Param("usuarioId") Long usuarioId,
            @Param("fechaDesde") LocalDate fechaDesde,
            @Param("fechaHasta") LocalDate fechaHasta
    );


}