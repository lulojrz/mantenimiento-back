package com.mantenimiento.model;

import com.mantenimiento.model.enums.RolUsuario;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

@Entity
@Table(name = "usuarios", indexes = {
        @Index(name = "idx_usuarios_activo_id", columnList = "activo, id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false, length = 100)
    private String apellido;

    @Column(length = 30)
    private String telefono;

    @Column(length = 150, unique = true, nullable = false)
    private String email;

    @Column(name = "password_hash", nullable = false)
    @JsonIgnore
    private String passwordHash;

    @Column(name = "alias_habitual", length = 100)
    private String aliasHabitual;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "congregacion_id", nullable = false)
    private Congregacion congregacion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RolUsuario rol = RolUsuario.solicitante;

    @Column(nullable = false)
    private Boolean activo = true;

    @JsonIgnore
    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    @Column(name = "creado_en", insertable = false, updatable = false)
    private LocalDateTime creadoEn;

    public void setPassword(@Nullable String encode) {
    }
}