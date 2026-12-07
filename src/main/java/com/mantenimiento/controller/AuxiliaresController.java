package com.mantenimiento.controller;

import com.mantenimiento.model.Congregacion;
import com.mantenimiento.model.Rubro;
import com.mantenimiento.repository.CongregacionRepository;
import com.mantenimiento.repository.RubroRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class AuxiliaresController {

    @Autowired
    private CongregacionRepository congregacionRepository;

    @Autowired
    private RubroRepository rubroRepository;

    @GetMapping("/congregaciones")
    public List<Congregacion> listarCongregaciones() {
        return congregacionRepository.findAll();
    }

    @PostMapping("/congregaciones")
    public Congregacion crearCongregacion(@RequestBody Congregacion congregacion) {
        return congregacionRepository.save(congregacion);
    }

    @GetMapping("/rubros")
    public List<Rubro> listarRubros() {
        return rubroRepository.findAll();
    }

    @PostMapping("/rubros")
    public Rubro crearRubro(@RequestBody Rubro rubro) {
        return rubroRepository.save(rubro);
    }
}