package com.mantenimiento.controller;

import com.mantenimiento.DTO.ChangePasswordDTO;
import com.mantenimiento.DTO.LoginDTO;
import com.mantenimiento.model.Usuario;
import com.mantenimiento.repository.UsuarioRepository;
import com.mantenimiento.security.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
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

    @PatchMapping("/change-password")
    @Transactional
    public ResponseEntity<?> changePassword(
            @RequestBody(required = false) ChangePasswordDTO request,
            Authentication authentication) {
        if (authentication == null || !(authentication.getCredentials() instanceof Long userId)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje", "Debes iniciar sesión para cambiar la contraseña."));
        }
        if (request == null || request.getCurrentPassword() == null || request.getCurrentPassword().isBlank()
                || request.getNewPassword() == null || request.getNewPassword().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "Completa la contraseña actual y la nueva contraseña."));
        }

        String newPassword = request.getNewPassword();
        int passwordLength = newPassword.codePointCount(0, newPassword.length());
        int passwordBytes = newPassword.getBytes(StandardCharsets.UTF_8).length;
        if (passwordLength < 12) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "La nueva contraseña debe tener al menos 12 caracteres."));
        }
        if (passwordBytes > 72) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "La nueva contraseña excede el máximo permitido de 72 bytes."));
        }

        Usuario usuario = usuarioRepository.findById(userId).orElse(null);
        if (usuario == null || !Boolean.TRUE.equals(usuario.getActivo())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje", "La sesión ya no es válida."));
        }
        if (!passwordEncoder.matches(request.getCurrentPassword(), usuario.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje", "La contraseña actual es incorrecta."));
        }
        if (passwordEncoder.matches(newPassword, usuario.getPasswordHash())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "La nueva contraseña debe ser diferente a la actual."));
        }

        usuario.setPasswordHash(passwordEncoder.encode(newPassword));
        usuario.setTokenVersion(usuario.getTokenVersion() + 1);
        Usuario updatedUser = usuarioRepository.save(usuario);
        return ResponseEntity.ok(Map.of(
                "mensaje", "La contraseña se actualizó correctamente. Se cerraron las demás sesiones.",
                "token", jwtUtil.generateToken(updatedUser)
        ));
    }
}