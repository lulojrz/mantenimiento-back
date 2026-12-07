package com.mantenimiento.repository;

import com.mantenimiento.model.Rubro;
import com.mantenimiento.model.enums.TipoRubro;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RubroRepository extends JpaRepository<Rubro, Long> {
    List<Rubro> findByTipo(TipoRubro tipo);
}