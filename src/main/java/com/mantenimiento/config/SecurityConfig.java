package com.mantenimiento.config;

import com.mantenimiento.security.JwtRequestFilter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Autowired
    private JwtRequestFilter jwtRequestFilter;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 1. Preflight CORS, rutas públicas (Login) y despacho de errores de Spring
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/auth/**", "/error","/api/usuarios/crear","/api/congregaciones","/api/gastos").permitAll()

                        // 2. Gestión de Usuarios: Solo administrador del salón
                        .requestMatchers("/api/usuarios/**").hasRole("administrador_salon")

                        // 3. Flujo de Tesorería (Aprobar, Rechazar, Pagar): Solo admin o tesoreros
                        .requestMatchers(HttpMethod.PATCH, "/api/gastos/*/aprobar", "/api/gastos/*/rechazar", "/api/gastos/*/pagar","/api/usuarios/${id}")
                        .hasAnyRole("administrador_salon", "tesorero_congregacion")

                        // 4. Crear o consultar gastos y auxiliares: Todos los roles autenticados
                        .requestMatchers("/api/gastos/**", "/api/rubros/**", "/api/congregaciones/**")
                        .hasAnyRole("administrador_salon", "tesorero_congregacion", "auditor", "solicitante")

                        // 5. Cualquier otra petición requiere estar autenticado
                        .anyRequest().authenticated()
                );

        // Ejecutamos nuestro filtro JWT antes del filtro estándar de Spring Security
        http.addFilterBefore(jwtRequestFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    // Configuración global de CORS para permitir peticiones desde React
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of("*")); // En producción restringir al dominio de React
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}