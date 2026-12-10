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
import org.springframework.web.client.RestClientException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

        Usuario usuarioAutenticado = getAuthenticatedUser(authentication);
        boolean esSolicitante = hasRole(authentication, "solicitante");
        boolean consultaSusGastos = usuarioId != null &&
                usuarioId.equals(usuarioAutenticado.getId()) &&
                hasRole(authentication, "tesorero_congregacion");
        if (esSolicitante || consultaSusGastos) {
            Set<Long> congregacionesPermitidas = getOwnAndSharedCongregationIds(usuarioAutenticado);
            if (congregacionId != null && !congregacionesPermitidas.contains(congregacionId)) {
                return ResponseEntity.ok(List.of());
            }
            List<Long> scope = congregacionId == null
                    ? new ArrayList<>(congregacionesPermitidas)
                    : List.of(congregacionId);
            List<Gasto> gastosPropios = new ArrayList<>();
            for (Long scopeCongregacionId : scope) {
                gastosPropios.addAll(gastoRepository.buscarGastosFiltrados(
                        estado, rubroId, scopeCongregacionId, usuarioAutenticado.getId(), fechaDesde, fechaHasta
                ));
            }
            gastosPropios.sort(Comparator.comparing(Gasto::getFechaGasto, Comparator.reverseOrder())
                    .thenComparing(Gasto::getId, Comparator.reverseOrder()));
            return ResponseEntity.ok(gastosPropios);
        }

        Set<Long> congregacionesVisibles = getVisibleCongregationIds(usuarioAutenticado, authentication);
        if (congregacionId != null && !congregacionesVisibles.contains(congregacionId)) {
            return ResponseEntity.ok(List.of());
        }

        List<Long> scope = congregacionId == null
                ? new ArrayList<>(congregacionesVisibles)
                : List.of(congregacionId);
        List<Gasto> gastos = new ArrayList<>();
        for (Long scopeCongregacionId : scope) {
            gastos.addAll(gastoRepository.buscarGastosFiltrados(
                    estado, rubroId, scopeCongregacionId, usuarioId, fechaDesde, fechaHasta
            ));
        }
        gastos.sort(Comparator.comparing(Gasto::getFechaGasto, Comparator.reverseOrder())
                .thenComparing(Gasto::getId, Comparator.reverseOrder()));
        return ResponseEntity.ok(gastos);
    }




    // 2. Obtener detalle de un gasto por ID validando permisos del JWT
    @GetMapping("/{id}")
    public ResponseEntity<?> obtenerPorId(@PathVariable Long id, Authentication authentication) {
        Usuario usuarioAutenticado = getAuthenticatedUser(authentication);

        return gastoRepository.findByIdConDetalles(id)
                .map(gasto -> {
                    if (!puedeVerGasto(gasto, usuarioAutenticado, authentication)) {
                        return ResponseEntity.notFound().build();
                    }
                    return ResponseEntity.ok(gasto);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/comprobante")
    public ResponseEntity<?> obtenerEnlaceComprobante(@PathVariable Long id, Authentication authentication) {
        Usuario usuarioAutenticado = getAuthenticatedUser(authentication);
        return gastoRepository.findByIdConDetalles(id)
                .map(gasto -> {
                    if (!puedeVerGasto(gasto, usuarioAutenticado, authentication)) {
                        return ResponseEntity.notFound().build();
                    }
                    if (gasto.getComprobantePath() == null || gasto.getComprobantePath().isBlank()) {
                        return ResponseEntity.notFound().build();
                    }
                    try {
                        return ResponseEntity.ok(Map.of(
                                "signedUrl",
                                storageService.generarUrlFirmada(gasto.getComprobantePath())
                        ));
                    } catch (IllegalArgumentException e) {
                        return ResponseEntity.badRequest().body(Map.of("mensaje", e.getMessage()));
                    } catch (RestClientException e) {
                        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                                .body(Map.of("mensaje", "No se pudo obtener el comprobante desde Supabase"));
                    }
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
            Usuario usuarioAutenticado = getAuthenticatedUser(authentication);
            Congregacion congregacion = congregacionRepository.findById(dto.getCongregacionId())
                    .orElseThrow(() -> new RuntimeException("Congregación no encontrada"));
            if (!esCongregacionPermitidaParaSolicitar(congregacion, usuarioAutenticado)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(Map.of("mensaje", "Solo puedes cargar gastos para tu congregación o Todas las congregaciones"));
            }
            Rubro rubro = rubroRepository.findById(dto.getRubroId())
                    .orElseThrow(() -> new RuntimeException("Rubro no encontrado"));

            Gasto gasto = new Gasto();
            gasto.setTipoBeneficiario(dto.getTipoBeneficiario());
            gasto.setUsuario(usuarioAutenticado);

            if (dto.getTipoBeneficiario() == TipoBeneficiario.usuario_interno) {
                if (dto.getUsuarioId() != null && !dto.getUsuarioId().equals(usuarioAutenticado.getId())) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .body(Map.of("mensaje", "Solo puedes registrar gastos a tu nombre"));
                }
            }

            // Si adjuntó un comprobante, guardamos su ruta para firmarla cuando un usuario autorizado la abra
            if (archivo != null && !archivo.isEmpty()) {
                String rutaComprobante = storageService.subirComprobante(archivo, "tickets");
                gasto.setComprobantePath(rutaComprobante);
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
        Usuario usuarioAutenticado = getAuthenticatedUser(authentication);

        return gastoRepository.findById(id).map(gasto -> {
            if (!puedeVerGasto(gasto, usuarioAutenticado, authentication)) {
                return ResponseEntity.notFound().build();
            }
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
        Usuario usuarioAutenticado = getAuthenticatedUser(authentication);

        return gastoRepository.findById(id).map(gasto -> {
            if (!puedeVerGasto(gasto, usuarioAutenticado, authentication)) {
                return ResponseEntity.notFound().build();
            }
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
        Usuario usuarioAutenticado = getAuthenticatedUser(authentication);

        return gastoRepository.findById(id).map(gasto -> {
            if (!puedeVerGasto(gasto, usuarioAutenticado, authentication)) {
                return ResponseEntity.notFound().build();
            }
            if (gasto.getEstado() != EstadoGasto.aprobado) {
                return ResponseEntity.badRequest()
                        .body(Map.of("mensaje", "El gasto debe estar aprobado antes de registrar el pago"));
            }

            try {
                Usuario pagador = usuarioRepository.findById(usuarioPagadorId)
                        .orElseThrow(() -> new RuntimeException("Usuario pagador no encontrado"));

                if (archivoPago != null && !archivoPago.isEmpty()) {
                    String rutaPago = storageService.subirComprobante(archivoPago, "pagos");
                    gasto.setComprobantePagoPath(rutaPago);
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

    private Usuario getAuthenticatedUser(Authentication authentication) {
        Long userId = (Long) authentication.getCredentials();
        return usuarioRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("No se encontró el usuario autenticado"));
    }

    private boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role));
    }

    private Set<Long> getVisibleCongregationIds(Usuario user, Authentication authentication) {
        Set<Long> congregationIds = new LinkedHashSet<>();
        if (user.getCongregacion() != null && user.getCongregacion().getId() != null) {
            congregationIds.add(user.getCongregacion().getId());
        }

        if (hasRole(authentication, "administrador_salon")) {
            congregationIds.addAll(getSharedCongregationIds());
        }
        return congregationIds;
    }

    private Set<Long> getOwnAndSharedCongregationIds(Usuario user) {
        Set<Long> congregationIds = new LinkedHashSet<>();
        if (user.getCongregacion() != null && user.getCongregacion().getId() != null) {
            congregationIds.add(user.getCongregacion().getId());
        }
        congregationIds.addAll(getSharedCongregationIds());
        return congregationIds;
    }

    private Set<Long> getSharedCongregationIds() {
        Set<Long> congregationIds = new LinkedHashSet<>();
        congregacionRepository.findAll().stream()
                .filter(this::esCategoriaCompartida)
                .map(Congregacion::getId)
                .forEach(congregationIds::add);
        return congregationIds;
    }

    private boolean puedeVerGasto(Gasto gasto, Usuario user, Authentication authentication) {
        if (hasRole(authentication, "solicitante")) {
            return gasto.getUsuario() != null && gasto.getUsuario().getId().equals(user.getId());
        }
        Long gastoCongregacionId = gasto.getCongregacion() == null ? null : gasto.getCongregacion().getId();
        return gastoCongregacionId != null &&
                getVisibleCongregationIds(user, authentication).contains(gastoCongregacionId);
    }

    private boolean esCongregacionPermitidaParaSolicitar(Congregacion congregation, Usuario user) {
        if (congregation == null || congregation.getId() == null || user.getCongregacion() == null) {
            return false;
        }
        return congregation.getId().equals(user.getCongregacion().getId()) || esCategoriaCompartida(congregation);
    }

    private boolean esCategoriaCompartida(Congregacion congregation) {
        String normalizedName = Normalizer.normalize(
                        congregation.getNombre() == null ? "" : congregation.getNombre(),
                        Normalizer.Form.NFD
                )
                .replaceAll("\\p{M}", "")
                .replaceAll("[^a-zA-Z0-9]", "")
                .toLowerCase(java.util.Locale.ROOT);
        return normalizedName.equals("todaslascongregaciones");
    }
}