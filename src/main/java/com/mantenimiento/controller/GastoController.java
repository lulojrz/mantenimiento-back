package com.mantenimiento.controller;

import com.mantenimiento.DTO.GastoDTO;
import com.mantenimiento.Supabase.SupabaseStorageService;
import com.mantenimiento.model.Congregacion;
import com.mantenimiento.model.Gasto;
import com.mantenimiento.model.Rubro;
import com.mantenimiento.model.Usuario;
import com.mantenimiento.model.enums.EstadoGasto;
import com.mantenimiento.model.enums.TipoBeneficiario;
import com.mantenimiento.repository.CongregacionRepository;
import com.mantenimiento.repository.GastoRepository;
import com.mantenimiento.repository.RubroRepository;
import com.mantenimiento.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/gastos")
@CrossOrigin(origins = "*")
public class GastoController {

    @Autowired
    private GastoRepository gastoRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CongregacionRepository congregacionRepository;

    @Autowired
    private RubroRepository rubroRepository;

    @Autowired
    private SupabaseStorageService storageService;

    // 1. Obtener gastos con filtros opcionales y control de visibilidad según rol del JWT
    @GetMapping
    public ResponseEntity<List<Gasto>> listarGastos(
            @RequestParam(required = false) EstadoGasto estado,
            @RequestParam(required = false) Long rubroId,
            @RequestParam(required = false) Long congregacionId,
            @RequestParam(required = false) Long usuarioId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
            Authentication authentication) {

        Long usuarioAutenticadoId = (Long) authentication.getCredentials();
        boolean esSolicitante = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_solicitante"));

        // Si es solicitante, forzamos su propio ID para que no pueda ver gastos de otros
        Long filtroUsuarioId = esSolicitante ? usuarioAutenticadoId : usuarioId;

        List<Gasto> gastos = gastoRepository.buscarGastosFiltrados(
                estado, rubroId, congregacionId, filtroUsuarioId, fechaDesde, fechaHasta
        );

        return ResponseEntity.ok(gastos);
    }




    // 2. Obtener detalle de un gasto por ID validando permisos del JWT
    @GetMapping("/{id}")
    public ResponseEntity<?> obtenerPorId(@PathVariable Long id, Authentication authentication) {
        Long usuarioAutenticadoId = (Long) authentication.getCredentials();
        boolean esSolicitante = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_solicitante"));

        return gastoRepository.findByIdConDetalles(id)
                .map(gasto -> {
                    if (esSolicitante && (gasto.getUsuario() == null || !gasto.getUsuario().getId().equals(usuarioAutenticadoId))) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                                .body(Map.of("mensaje", "No tienes permisos para ver el detalle de este gasto"));
                    }
                    return ResponseEntity.ok(gasto);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    // 3. Cargar nuevo gasto con comprobante adjunto en Supabase
    @PostMapping(value = "/cargar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> crearGasto(
            @ModelAttribute GastoDTO dto,
            @RequestParam(value = "archivo", required = false) MultipartFile archivo,
            Authentication authentication) {
        try {
            Congregacion congregacion = congregacionRepository.findById(dto.getCongregacionId())
                    .orElseThrow(() -> new RuntimeException("Congregación no encontrada"));
            Rubro rubro = rubroRepository.findById(dto.getRubroId())
                    .orElseThrow(() -> new RuntimeException("Rubro no encontrado"));

            Gasto gasto = new Gasto();
            gasto.setTipoBeneficiario(dto.getTipoBeneficiario());

            if (dto.getTipoBeneficiario() == TipoBeneficiario.usuario_interno) {
                Long idToken = (authentication != null) ? (Long) authentication.getCredentials() : null;
                Long idBeneficiario = (dto.getUsuarioId() != null) ? dto.getUsuarioId() : idToken;

                if (idBeneficiario == null) {
                    return ResponseEntity.badRequest()
                            .body(Map.of("mensaje", "Debe indicar un usuario beneficiario o enviar un token válido"));
                }

                Usuario usuario = usuarioRepository.findById(idBeneficiario)
                        .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
                gasto.setUsuario(usuario);
            }

            // Si adjuntó un comprobante, lo subimos a Supabase y guardamos la URL resultante
            if (archivo != null && !archivo.isEmpty()) {
                String urlComprobante = storageService.subirComprobante(archivo, "tickets");
                gasto.setComprobantePath(urlComprobante);
            } else {
                gasto.setComprobantePath(dto.getComprobantePath());
            }

            gasto.setProveedorExterno(dto.getProveedorExterno());
            gasto.setCongregacion(congregacion);
            gasto.setRubro(rubro);
            gasto.setFechaGasto(dto.getFechaGasto());
            gasto.setConcepto(dto.getConcepto());
            gasto.setMonto(dto.getMonto());
            gasto.setAliasTransferencia(dto.getAliasTransferencia());
            gasto.setEstado(EstadoGasto.pendiente);

            return ResponseEntity.ok(gastoRepository.save(gasto));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("mensaje", "Error al registrar el gasto: " + e.getMessage()));
        }
    } // <-- Esta era la llave de cierre que faltaba

    // 4. PANTALLA AUTORIZAR: Aprobar gasto usando JWT
    @PatchMapping("/{id}/aprobar")
    public ResponseEntity<?> aprobarGasto(@PathVariable Long id, Authentication authentication) {
        Long usuarioAutorizadorId = (Long) authentication.getCredentials();

        return gastoRepository.findById(id).map(gasto -> {
            if (gasto.getEstado() != EstadoGasto.pendiente) {
                return ResponseEntity.badRequest()
                        .body(Map.of("mensaje", "Solo se pueden aprobar gastos en estado pendiente"));
            }

            Usuario autorizador = usuarioRepository.findById(usuarioAutorizadorId)
                    .orElseThrow(() -> new RuntimeException("Usuario autorizador no encontrado"));

            gasto.setEstado(EstadoGasto.aprobado);
            gasto.setAutorizadoPorUsuario(autorizador);
            return ResponseEntity.ok(gastoRepository.save(gasto));
        }).orElse(ResponseEntity.notFound().build());
    }

    // 5. PANTALLA AUTORIZAR: Rechazar gasto (con motivo y trazabilidad del JWT)
    @PatchMapping("/{id}/rechazar")
    public ResponseEntity<?> rechazarGasto(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication authentication) {

        String motivo = (body != null) ? body.get("motivoRechazo") : null;
        if (motivo == null || motivo.trim().isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "Debe especificar un motivo de rechazo"));
        }

        Long usuarioRechazadorId = (Long) authentication.getCredentials();

        return gastoRepository.findById(id).map(gasto -> {
            if (gasto.getEstado() != EstadoGasto.pendiente) {
                return ResponseEntity.badRequest()
                        .body(Map.of("mensaje", "Solo se pueden rechazar gastos en estado pendiente"));
            }

            Usuario rechazador = usuarioRepository.findById(usuarioRechazadorId)
                    .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));

            gasto.setEstado(EstadoGasto.rechazado);
            gasto.setMotivoRechazo(motivo.trim());
            gasto.setRechazadoPorUsuario(rechazador);
            return ResponseEntity.ok(gastoRepository.save(gasto));
        }).orElse(ResponseEntity.notFound().build());
    }

    // 6. PANTALLA PAGAR: Registrar pago realizado usando JWT (y recibo opcional en Supabase)
    @PatchMapping("/{id}/pagar")
    public ResponseEntity<?> registrarPago(
            @PathVariable Long id,
            @RequestParam(value = "archivoPago", required = false) MultipartFile archivoPago,
            @RequestParam(value = "comprobantePagoPath", required = false) String comprobantePagoPath,
            Authentication authentication) {

        Long usuarioPagadorId = (Long) authentication.getCredentials();

        return gastoRepository.findById(id).map(gasto -> {
            if (gasto.getEstado() != EstadoGasto.aprobado) {
                return ResponseEntity.badRequest()
                        .body(Map.of("mensaje", "El gasto debe estar aprobado antes de registrar el pago"));
            }

            try {
                Usuario pagador = usuarioRepository.findById(usuarioPagadorId)
                        .orElseThrow(() -> new RuntimeException("Usuario pagador no encontrado"));

                if (archivoPago != null && !archivoPago.isEmpty()) {
                    String urlPago = storageService.subirComprobante(archivoPago, "pagos");
                    gasto.setComprobantePagoPath(urlPago);
                } else if (comprobantePagoPath != null && !comprobantePagoPath.isBlank()) {
                    gasto.setComprobantePagoPath(comprobantePagoPath);
                }

                gasto.setEstado(EstadoGasto.pagado);
                gasto.setPagadoPorUsuario(pagador);
                gasto.setFechaPago(LocalDateTime.now());

                return ResponseEntity.ok(gastoRepository.save(gasto));
            } catch (Exception e) {
                return ResponseEntity.internalServerError()
                        .body(Map.of("mensaje", "Error al registrar el pago: " + e.getMessage()));
            }
        }).orElse(ResponseEntity.notFound().build());
    }
}