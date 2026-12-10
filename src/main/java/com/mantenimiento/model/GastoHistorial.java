package com.mantenimiento.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "gasto_historial", indexes = {
        @Index(name = "idx_gasto_historial_gasto_fecha", columnList = "gasto_id, creado_en")
})
@Getter
@Setter
@NoArgsConstructor
public class GastoHistorial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gasto_id", nullable = false)
    private Long gastoId;

    @Column(nullable = false, length = 30)
    private String accion;

    @Column(name = "estado_anterior", length = 30)
    private String estadoAnterior;

    @Column(name = "estado_nuevo", nullable = false, length = 30)
    private String estadoNuevo;

    @Column(name = "actor_id", nullable = false)
    private Long actorId;

    @Column(name = "actor_nombre", nullable = false, length = 205)
    private String actorNombre;

    @Column(length = 1000)
    private String motivo;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();
}
