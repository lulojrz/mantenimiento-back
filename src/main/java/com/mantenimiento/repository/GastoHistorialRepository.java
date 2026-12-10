package com.mantenimiento.repository;

import com.mantenimiento.model.GastoHistorial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GastoHistorialRepository extends JpaRepository<GastoHistorial, Long> {
    List<GastoHistorial> findByGastoIdOrderByCreadoEnDescIdDesc(Long gastoId);
}
