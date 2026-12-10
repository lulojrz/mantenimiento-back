package com.mantenimiento.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.mantenimiento.model.enums.EstadoGasto;
import com.mantenimiento.model.enums.TipoBeneficiario;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "gastos",
        indexes = {
                @Index(name = "idx_gastos_congregacion_fecha", columnList = "congregacion_id, fecha_gasto"),
                @Index(name = "idx_gastos_estado_fecha", columnList = "estado, fecha_gasto"),
                @Index(name = "idx_gastos_usuario_fecha", columnList = "usuario_id, fecha_gasto"),
                @Index(name = "idx_gastos_fecha_rubro", columnList = "fecha_gasto, rubro_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Gasto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_beneficiario", nullable = false)
    private TipoBeneficiario tipoBeneficiario = TipoBeneficiario.usuario_interno;

    // Usuario que registra la solicitud; también es el beneficiario cuando el tipo es interno
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler", "passwordHash"})
    private Usuario usuario;

    // Nombre de la empresa o proveedor (si es externo)
    @Column(name = "proveedor_externo", length = 150)
    private String proveedorExterno;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "congregacion_id", nullable = false)
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Congregacion congregacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rubro_id", nullable = false)
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Rubro rubro;

    @Column(name = "fecha_gasto", nullable = false)
    private LocalDate fechaGasto;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String concepto;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal monto;

    @Column(name = "alias_transferencia", length = 100)
    private String aliasTransferencia;

    @Column(name = "comprobante_path")
    private String comprobantePath;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoGasto estado = EstadoGasto.pendiente;

    @Column(name = "motivo_rechazo")
    private String motivoRechazo;

    // Trazabilidad de Aprobación, Rechazo y Pago
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autorizado_por_usuario_id")
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler", "passwordHash"})
    private Usuario autorizadoPorUsuario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rechazado_por_usuario_id")
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler", "passwordHash"})
    private Usuario rechazadoPorUsuario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pagado_por_usuario_id")
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler", "passwordHash"})
    private Usuario pagadoPorUsuario;

    @Column(name = "fecha_pago")
    private LocalDateTime fechaPago;

    @Column(name = "comprobante_pago_path")
    private String comprobantePagoPath;

    @Column(name = "creado_en", insertable = false, updatable = false)
    private LocalDateTime creadoEn;

    @Column(name = "actualizado_en", insertable = false, updatable = false)
    private LocalDateTime actualizadoEn;
}