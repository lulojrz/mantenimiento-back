package com.mantenimiento.security;

import com.mantenimiento.model.Usuario;
import com.mantenimiento.repository.UsuarioRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

@Component
public class JwtRequestFilter extends OncePerRequestFilter {

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        final String authorizationHeader = request.getHeader("Authorization");

        String email = null;
        String jwt = null;

        // 1. Verificar si viene el header "Authorization: Bearer <token>"
        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            jwt = authorizationHeader.substring(7);
            try {
                email = jwtUtil.extractEmail(jwt);
            } catch (Exception e) {
                // Si el token expiró o fue manipulado, no autenticamos y dejamos que SecurityConfig rechace (401/403)
                logger.warn("Token JWT inválido o expirado: " + e.getMessage());
            }
        }

        // 2. Si obtuvimos el email y aún no hay sesión en el contexto de Spring
        if (email != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            if (jwtUtil.validateToken(jwt, email)) {
                Long userId = jwtUtil.extractUserId(jwt);
                String tokenRole = jwtUtil.extractRol(jwt);
                int tokenVersion = jwtUtil.extractTokenVersion(jwt);
                Usuario user = userId == null ? null : usuarioRepository.findById(userId).orElse(null);

                if (user != null
                        && Boolean.TRUE.equals(user.getActivo())
                        && user.getEmail().equalsIgnoreCase(email)
                        && user.getRol() != null
                        && user.getRol().name().equals(tokenRole)
                        && user.getTokenVersion() == tokenVersion) {
                    SimpleGrantedAuthority authority = new SimpleGrantedAuthority("ROLE_" + user.getRol().name());
                    UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                            user.getEmail(),
                            user.getId(),
                            Collections.singletonList(authority)
                    );

                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            }
        }

        chain.doFilter(request, response);
    }
}