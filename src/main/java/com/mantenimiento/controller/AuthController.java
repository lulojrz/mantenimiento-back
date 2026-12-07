package com.mantenimiento.controller;

import com.mantenimiento.DTO.LoginDTO;
import com.mantenimiento.model.Usuario;
import com.mantenimiento.repository.UsuarioRepository;
import com.mantenimiento.security.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

        import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*") // Permite peticiones desde el frontend (React/PWA)
public class AuthController {

    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtUtil jwtUtil;

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginDTO loginDTO) {
        Optional<Usuario> usuarioOpt = usuarioRepository.findByEmail(loginDTO.getEmail());

        if (usuarioOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje", "Credenciales inválidas"));
        }

        Usuario usuario = usuarioOpt.get();

        if (!usuario.getActivo()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("mensaje", "El usuario se encuentra desactivado"));
        }

        // Validación segura contra el hash guardado en la BD
        if (!passwordEncoder.matches(loginDTO.getPassword(), usuario.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje", "Credenciales inválidas"));
        }

        // 1. Generar el token JWT
        String token = jwtUtil.generateToken(usuario);

        // 2. Retornar el token junto con los datos seguros del usuario (sin passwordHash)
        Map<String, Object> respuesta = Map.of(
                "token", token,
                "id", usuario.getId(),
                "nombre", usuario.getNombre(),
                "apellido", usuario.getApellido(),
                "telefono",usuario.getTelefono(),
                "email", usuario.getEmail(),
                "rol", usuario.getRol().name(),
                "congregacion", Map.of(
                        "id", usuario.getCongregacion().getId(),
                        "nombre", usuario.getCongregacion().getNombre()
                )
        );

        return ResponseEntity.ok(respuesta);
    }
}