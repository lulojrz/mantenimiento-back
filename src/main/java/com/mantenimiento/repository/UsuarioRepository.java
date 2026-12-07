package com.mantenimiento.repository;

import com.mantenimiento.model.Usuario;
import com.mantenimiento.model.enums.RolUsuario;
import org.springframework.data.jpa.repository.JpaRepository;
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
}