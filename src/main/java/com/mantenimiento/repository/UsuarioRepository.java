package com.mantenimiento.repository;

import com.mantenimiento.model.Usuario;
import com.mantenimiento.model.enums.RolUsuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    // Necesario para el Login / Autenticación
    Optional<Usuario> findByEmail(String email);

    // Buscar usuarios activos por congregación
    List<Usuario> findByCongregacionIdAndActivoTrue(Long congregacionId);

    // Buscar usuarios por rol (ej. todos los tesoreros o administradores)
    List<Usuario> findByRol(RolUsuario rol);

    @Query("SELECT u FROM Usuario u WHERE (:activo IS NULL OR u.activo = :activo) " +
            "AND (:busqueda IS NULL OR LOWER(CONCAT(u.nombre, ' ', u.apellido)) LIKE LOWER(CONCAT('%', :busqueda, '%')) " +
            "OR LOWER(u.email) LIKE LOWER(CONCAT('%', :busqueda, '%')) " +
            "OR LOWER(COALESCE(u.telefono, '')) LIKE LOWER(CONCAT('%', :busqueda, '%')) " +
            "OR LOWER(COALESCE(u.aliasHabitual, '')) LIKE LOWER(CONCAT('%', :busqueda, '%')))")
    Page<Usuario> buscarPaginado(
            @Param("activo") Boolean activo,
            @Param("busqueda") String busqueda,
            Pageable pageable
    );
}