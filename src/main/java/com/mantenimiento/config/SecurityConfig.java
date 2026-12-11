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
                        // 1. Preflight CORS, rutas públicas (Login, registro inicial y catálogo de congregaciones)
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.PATCH, "/api/auth/change-password").authenticated()
                        .requestMatchers("/api/auth/**", "/error", "/api/usuarios/crear").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/congregaciones").permitAll()

                        // 2. Gestión de Usuarios: Solo administrador del salón
                        .requestMatchers("/api/usuarios/**").hasRole("administrador_salon")
                        .requestMatchers(HttpMethod.POST, "/api/congregaciones").hasRole("administrador_salon")
                        .requestMatchers("/api/notificaciones/**").authenticated()

                        // 3. Aprobar, Rechazar y Pagar gastos: Exclusivo de administrador_salon
                        .requestMatchers(HttpMethod.PATCH, "/api/gastos/*/aprobar", "/api/gastos/*/rechazar", "/api/gastos/*/pagar")
                        .hasRole("administrador_salon")

                        // 4. Crear o consultar gastos y auxiliares (rubros, congregaciones): Los 3 roles vigentes
                        .requestMatchers("/api/gastos/**", "/api/rubros/**", "/api/congregaciones/**")
                        .hasAnyRole("administrador_salon", "tesorero_congregacion", "solicitante")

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
        configuration.setAllowedOrigins(List.of(
                "http://localhost:5173",
                "https://mantenimiento-salon.netlify.app"
        ));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Origin", "X-Requested-With"));
        configuration.setExposedHeaders(List.of("Authorization"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}