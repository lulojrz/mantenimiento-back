package com.mantenimiento.repository;

import com.mantenimiento.model.Congregacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CongregacionRepository extends JpaRepository<Congregacion, Long> {
    Optional<Congregacion> findByNombre(String nombre);
}