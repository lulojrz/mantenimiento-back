package com.mantenimiento.controller;

import com.mantenimiento.model.Notificacion;
import com.mantenimiento.repository.NotificacionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notificaciones")
public class NotificacionController {

    @Autowired
    private NotificacionRepository notificacionRepository;

    @GetMapping
    public ResponseEntity<?> listar(Authentication authentication) {
        Long userId = (Long) authentication.getCredentials();
        List<Notificacion> notifications = notificacionRepository.findTop10ByUsuarioIdAndLeidaFalseOrderByCreadoEnDescIdDesc(userId);
        long unreadCount = notificacionRepository.countByUsuarioIdAndLeidaFalse(userId);
        return ResponseEntity.ok(Map.of("notificaciones", notifications, "noLeidas", unreadCount));
    }

    @PatchMapping("/{id}/leida")
    public ResponseEntity<?> marcarLeida(@PathVariable Long id, Authentication authentication) {
        Long userId = (Long) authentication.getCredentials();
        return notificacionRepository.findByIdAndUsuarioId(id, userId)
                .map(notification -> {
                    notification.setLeida(true);
                    return ResponseEntity.ok(notificacionRepository.save(notification));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/leidas")
    public ResponseEntity<?> marcarTodasLeidas(Authentication authentication) {
        Long userId = (Long) authentication.getCredentials();
        int updated = notificacionRepository.marcarTodasLeidas(userId);
        return ResponseEntity.ok(Map.of("actualizadas", updated));
    }
}
