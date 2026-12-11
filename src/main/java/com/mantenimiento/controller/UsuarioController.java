package com.mantenimiento.controller;

import com.mantenimiento.DTO.UsuarioDTO;
import com.mantenimiento.model.Congregacion;
import com.mantenimiento.model.Usuario;
import com.mantenimiento.model.enums.RolUsuario;
import com.mantenimiento.repository.CongregacionRepository;
import com.mantenimiento.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private CongregacionRepository congregacionRepository;


    @GetMapping
    public Page<Usuario> listarTodos(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Boolean activo,
            @RequestParam(required = false) String q) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        String search = q == null || q.isBlank() ? null : q.trim();
        return usuarioRepository.buscarPaginado(
                activo,
                search,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "id"))
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<Usuario> obtenerPorId(@PathVariable Long id) {
        return usuarioRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/crear")
    public ResponseEntity<?> crearUsuario(@RequestBody UsuarioDTO dto) {
        if (dto.getCongregacionId() == null) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", "La congregación es obligatoria"));
        }
        if (dto.getPassword() == null || dto.getPassword().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", "La contraseña es obligatoria"));
        }

        Congregacion congregacion = congregacionRepository.findById(dto.getCongregacionId())
                .orElseThrow(() -> new RuntimeException("Congregación no encontrada"));

        Usuario usuario = new Usuario();
        usuario.setNombre(dto.getNombre());
        usuario.setApellido(dto.getApellido());
        usuario.setEmail(dto.getEmail());
        usuario.setPasswordHash(passwordEncoder.encode(dto.getPassword()));
        usuario.setRol(RolUsuario.solicitante);
        usuario.setCongregacion(congregacion);
        usuario.setTelefono(dto.getTelefono());
        usuario.setAliasHabitual(dto.getAliasHabitual());
        usuario.setActivo(false);

        return ResponseEntity.ok(usuarioRepository.save(usuario));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Usuario> actualizarUsuario(@PathVariable Long id, @RequestBody Usuario usuarioDetails) {
        return usuarioRepository.findById(id).map(usuario -> {
            // Solo actualiza los campos si vienen presentes en el JSON
            if (usuarioDetails.getNombre() != null) {
                usuario.setNombre(usuarioDetails.getNombre());
            }
            if (usuarioDetails.getApellido() != null) {
                usuario.setApellido(usuarioDetails.getApellido());
            }
            if (usuarioDetails.getTelefono() != null) {
                usuario.setTelefono(usuarioDetails.getTelefono());
            }
            if (usuarioDetails.getEmail() != null) {
                usuario.setEmail(usuarioDetails.getEmail());
            }
            if (usuarioDetails.getAliasHabitual() != null) {
                usuario.setAliasHabitual(usuarioDetails.getAliasHabitual());
            }
            if (usuarioDetails.getRol() != null) {
                usuario.setRol(usuarioDetails.getRol());
            }
            if (usuarioDetails.getActivo() != null) {
                usuario.setActivo(usuarioDetails.getActivo());
            }
            // Protege la congregación para no pisarla con null
            if (usuarioDetails.getCongregacion() != null && usuarioDetails.getCongregacion().getId() != null) {
                usuario.setCongregacion(usuarioDetails.getCongregacion());
            }

            // Actualiza la contraseña solo si se envía explícitamente
            if (usuarioDetails.getPasswordHash() != null && !usuarioDetails.getPasswordHash().isEmpty()) {
                usuario.setPasswordHash(passwordEncoder.encode(usuarioDetails.getPasswordHash()));
                usuario.setTokenVersion(usuario.getTokenVersion() + 1);
            }

            return ResponseEntity.ok(usuarioRepository.save(usuario));
        }).orElse(ResponseEntity.notFound().build());
    }

    // Desactivar usuario sin borrar historial (Baja lógica para transparencia)
    @PatchMapping("/{id}/desactivar")
    public ResponseEntity<Usuario> desactivarUsuario(@PathVariable Long id) {
        return usuarioRepository.findById(id).map(usuario -> {
            usuario.setActivo(false);
            return ResponseEntity.ok(usuarioRepository.save(usuario));
        }).orElse(ResponseEntity.notFound().build());
    }
}