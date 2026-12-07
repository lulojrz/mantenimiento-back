package com.mantenimiento.DTO;

import com.mantenimiento.model.enums.TipoBeneficiario;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
public class GastoDTO {
    private TipoBeneficiario tipoBeneficiario;
    private Long usuarioId; // Si es reembolso a usuario interno
    private String proveedorExterno; // Si es factura/servicio externo
    private Long congregacionId;
    private Long rubroId;
    private LocalDate fechaGasto;
    private String concepto;
    private BigDecimal monto;
    private String aliasTransferencia;
    private String comprobantePath;
}