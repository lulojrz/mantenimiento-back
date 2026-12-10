package com.mantenimiento.repository;

import com.mantenimiento.model.Gasto;
import com.mantenimiento.model.enums.EstadoGasto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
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

    // Paged list for a role-authorized congregation scope.
    @Query(value = "SELECT g FROM Gasto g " +
            "JOIN FETCH g.congregacion " +
            "JOIN FETCH g.rubro " +
            "LEFT JOIN FETCH g.usuario " +
            "WHERE (:estado IS NULL OR g.estado = :estado) " +
            "AND (:q IS NULL OR LOWER(g.concepto) LIKE LOWER(CONCAT('%', :q, '%')) " +
            "OR LOWER(g.congregacion.nombre) LIKE LOWER(CONCAT('%', :q, '%')) " +
            "OR LOWER(g.rubro.nombre) LIKE LOWER(CONCAT('%', :q, '%')) " +
            "OR LOWER(g.usuario.nombre) LIKE LOWER(CONCAT('%', :q, '%')) " +
            "OR LOWER(g.usuario.apellido) LIKE LOWER(CONCAT('%', :q, '%')) " +
            "OR LOWER(g.proveedorExterno) LIKE LOWER(CONCAT('%', :q, '%')) " +
            "OR LOWER(g.aliasTransferencia) LIKE LOWER(CONCAT('%', :q, '%')) " +
            "OR (:gastoId IS NOT NULL AND g.id = :gastoId)) " +
            "AND (:rubroId IS NULL OR g.rubro.id = :rubroId) " +
            "AND g.congregacion.id IN :congregacionIds " +
            "AND (:usuarioId IS NULL OR g.usuario.id = :usuarioId) " +
            "AND (:fechaDesde IS NULL OR g.fechaGasto >= :fechaDesde) " +
            "AND (:fechaHasta IS NULL OR g.fechaGasto <= :fechaHasta)",
            countQuery = "SELECT COUNT(g) FROM Gasto g " +
                    "WHERE (:estado IS NULL OR g.estado = :estado) " +
                    "AND (:q IS NULL OR LOWER(g.concepto) LIKE LOWER(CONCAT('%', :q, '%')) " +
                    "OR LOWER(g.congregacion.nombre) LIKE LOWER(CONCAT('%', :q, '%')) " +
                    "OR LOWER(g.rubro.nombre) LIKE LOWER(CONCAT('%', :q, '%')) " +
                    "OR LOWER(g.usuario.nombre) LIKE LOWER(CONCAT('%', :q, '%')) " +
                    "OR LOWER(g.usuario.apellido) LIKE LOWER(CONCAT('%', :q, '%')) " +
                    "OR LOWER(g.proveedorExterno) LIKE LOWER(CONCAT('%', :q, '%')) " +
                    "OR LOWER(g.aliasTransferencia) LIKE LOWER(CONCAT('%', :q, '%')) " +
                    "OR (:gastoId IS NOT NULL AND g.id = :gastoId)) " +
                    "AND (:rubroId IS NULL OR g.rubro.id = :rubroId) " +
                    "AND g.congregacion.id IN :congregacionIds " +
                    "AND (:usuarioId IS NULL OR g.usuario.id = :usuarioId) " +
                    "AND (:fechaDesde IS NULL OR g.fechaGasto >= :fechaDesde) " +
                    "AND (:fechaHasta IS NULL OR g.fechaGasto <= :fechaHasta)")
    Page<Gasto> buscarGastosFiltrados(
            @Param("estado") EstadoGasto estado,
            @Param("q") String query,
            @Param("gastoId") Long gastoId,
            @Param("rubroId") Long rubroId,
            @Param("congregacionIds") Collection<Long> congregacionIds,
            @Param("usuarioId") Long usuarioId,
            @Param("fechaDesde") LocalDate fechaDesde,
            @Param("fechaHasta") LocalDate fechaHasta,
            Pageable pageable
    );

    @Query("SELECT g.estado, COUNT(g), COALESCE(SUM(g.monto), 0) FROM Gasto g " +
            "WHERE g.congregacion.id IN :congregacionIds " +
            "AND (:fechaDesde IS NULL OR g.fechaGasto >= :fechaDesde) " +
            "AND (:fechaHasta IS NULL OR g.fechaGasto <= :fechaHasta) " +
            "GROUP BY g.estado")
    List<Object[]> resumirPorEstado(
            @Param("congregacionIds") Collection<Long> congregacionIds,
            @Param("fechaDesde") LocalDate fechaDesde,
            @Param("fechaHasta") LocalDate fechaHasta
    );

    @Query("SELECT FUNCTION('YEAR', g.fechaGasto), FUNCTION('MONTH', g.fechaGasto), COUNT(g), COALESCE(SUM(g.monto), 0) " +
            "FROM Gasto g WHERE g.congregacion.id IN :congregacionIds " +
            "AND (:fechaDesde IS NULL OR g.fechaGasto >= :fechaDesde) " +
            "AND (:fechaHasta IS NULL OR g.fechaGasto <= :fechaHasta) " +
            "GROUP BY FUNCTION('YEAR', g.fechaGasto), FUNCTION('MONTH', g.fechaGasto) " +
            "ORDER BY FUNCTION('YEAR', g.fechaGasto), FUNCTION('MONTH', g.fechaGasto)")
    List<Object[]> resumirPorMes(
            @Param("congregacionIds") Collection<Long> congregacionIds,
            @Param("fechaDesde") LocalDate fechaDesde,
            @Param("fechaHasta") LocalDate fechaHasta
    );

}