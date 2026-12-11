package com.mantenimiento.controller;

import com.mantenimiento.DTO.GastoDTO;
import com.mantenimiento.Supabase.SupabaseStorageService;
import com.mantenimiento.model.Congregacion;
import com.mantenimiento.model.Gasto;
import com.mantenimiento.model.GastoHistorial;
import com.mantenimiento.model.Notificacion;
import com.mantenimiento.model.Rubro;
import com.mantenimiento.model.Usuario;
import com.mantenimiento.model.enums.EstadoGasto;
import com.mantenimiento.model.enums.TipoBeneficiario;
import com.mantenimiento.repository.CongregacionRepository;
import com.mantenimiento.repository.GastoRepository;
import com.mantenimiento.repository.GastoHistorialRepository;
import com.mantenimiento.repository.NotificacionRepository;
import com.mantenimiento.repository.RubroRepository;
import com.mantenimiento.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.client.RestClientException;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@RestController
@RequestMapping("/api/gastos")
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

    @Autowired
    private GastoHistorialRepository historialRepository;

    @Autowired
    private NotificacionRepository notificacionRepository;

    // 1. Obtener gastos con filtros opcionales y control de visibilidad según rol del JWT
    @GetMapping
    public ResponseEntity<Page<Gasto>> listarGastos(
            @RequestParam(required = false) EstadoGasto estado,
            @RequestParam(required = false) Long rubroId,
            @RequestParam(required = false) Long congregacionId,
            @RequestParam(required = false) Long usuarioId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {

        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Order.desc("fechaGasto"), Sort.Order.desc("id"))
        );
        Usuario usuarioAutenticado = getAuthenticatedUser(authentication);
        String query = q == null || q.isBlank() ? null : q.trim();
        Long gastoId = query != null && query.matches("\\d{1,18}") ? Long.valueOf(query) : null;
        boolean esSolicitante = hasRole(authentication, "solicitante");
        boolean consultaSusGastos = usuarioId != null &&
                usuarioId.equals(usuarioAutenticado.getId()) &&
                hasRole(authentication, "tesorero_congregacion");
        if (esSolicitante || consultaSusGastos) {
            Set<Long> congregacionesPermitidas = getOwnAndSharedCongregationIds(usuarioAutenticado);
            if (congregacionId != null && !congregacionesPermitidas.contains(congregacionId)) {
                return ResponseEntity.ok(Page.empty(pageable));
            }
            List<Long> scope = congregacionId == null ? new ArrayList<>(congregacionesPermitidas) : List.of(congregacionId);
            return ResponseEntity.ok(gastoRepository.buscarGastosFiltrados(
                    estado, query, gastoId, rubroId, scope, usuarioAutenticado.getId(), fechaDesde, fechaHasta, pageable
            ));
        }

        Set<Long> congregacionesVisibles = getVisibleCongregationIds(usuarioAutenticado, authentication);
        if (congregacionId != null && !congregacionesVisibles.contains(congregacionId)) {
            return ResponseEntity.ok(Page.empty(pageable));
        }

        List<Long> scope = congregacionId == null ? new ArrayList<>(congregacionesVisibles) : List.of(congregacionId);
        return ResponseEntity.ok(gastoRepository.buscarGastosFiltrados(
                estado, query, gastoId, rubroId, scope, usuarioId, fechaDesde, fechaHasta, pageable
        ));
    }

    @GetMapping("/estadisticas")
    public ResponseEntity<?> obtenerEstadisticas(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
            @RequestParam(required = false) Long congregacionId,
            Authentication authentication) {
        if (hasRole(authentication, "solicitante")) {
            return ResponseEntity.status(403).body(Map.of("mensaje", "No tienes permiso para consultar estas estadísticas."));
        }
        Usuario user = getAuthenticatedUser(authentication);
        Set<Long> visibleIds = getVisibleCongregationIds(user, authentication);
        if (congregacionId != null) {
            if (!visibleIds.contains(congregacionId)) {
                return ResponseEntity.status(403).body(Map.of("mensaje", "No tienes permiso para consultar esta congregación."));
            }
            visibleIds = Set.of(congregacionId);
        }
        if (visibleIds.isEmpty()) {
            return ResponseEntity.ok(Map.of("totalGastos", 0, "totalMonto", BigDecimal.ZERO,
                    "estados", List.of(), "meses", List.of()));
        }

        Map<String, AggregateStats> totalsByState = new LinkedHashMap<>();
        Map<YearMonth, Map<String, AggregateStats>> monthlyByState = new TreeMap<>();
        for (Object[] row : gastoRepository.resumirPorMesYEstado(visibleIds, fechaDesde, fechaHasta)) {
            YearMonth month = YearMonth.of(((Number) row[0]).intValue(), ((Number) row[1]).intValue());
            String state = row[2].toString();
            long count = ((Number) row[3]).longValue();
            BigDecimal amount = (BigDecimal) row[4];

            totalsByState.computeIfAbsent(state, ignored -> new AggregateStats()).add(count, amount);
            monthlyByState
                    .computeIfAbsent(month, ignored -> new LinkedHashMap<>())
                    .computeIfAbsent(state, ignored -> new AggregateStats())
                    .add(count, amount);
        }

        List<Map<String, Object>> estados = java.util.Arrays.stream(EstadoGasto.values())
                .map(state -> totalsByState.getOrDefault(state.name(), new AggregateStats()).toMap(state.name()))
                .toList();
        long totalGastos = totalsByState.values().stream().mapToLong(AggregateStats::getCount).sum();
        BigDecimal totalMonto = totalsByState.values().stream()
                .map(AggregateStats::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Map<String, Object>> meses = monthlyByState.entrySet().stream()
                .map(entry -> {
                    List<Map<String, Object>> monthlyStates = java.util.Arrays.stream(EstadoGasto.values())
                            .map(state -> entry.getValue()
                                    .getOrDefault(state.name(), new AggregateStats())
                                    .toMap(state.name()))
                            .toList();
                    long monthCount = monthlyStates.stream()
                            .mapToLong(state -> ((Number) state.get("cantidad")).longValue())
                            .sum();
                    BigDecimal monthAmount = monthlyStates.stream()
                            .map(state -> (BigDecimal) state.get("monto"))
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    return Map.<String, Object>of(
                            "mes", entry.getKey().toString(),
                            "cantidad", monthCount,
                            "monto", monthAmount,
                            "estados", monthlyStates
                    );
                })
                .toList();
        return ResponseEntity.ok(Map.of(
                "totalGastos", totalGastos,
                "totalMonto", totalMonto,
                "estados", estados,
                "meses", meses
        ));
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

    @GetMapping("/{id}/historial")
    public ResponseEntity<?> obtenerHistorial(@PathVariable Long id, Authentication authentication) {
        Usuario user = getAuthenticatedUser(authentication);
        return gastoRepository.findByIdConDetalles(id)
                .filter(gasto -> puedeVerGasto(gasto, user, authentication))
                .<ResponseEntity<?>>map(gasto -> ResponseEntity.ok(
                        historialRepository.findByGastoIdOrderByCreadoEnDescIdDesc(id)
                ))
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
    @Transactional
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

            EstadoGasto estadoAnterior = gasto.getEstado();
            gasto.setEstado(EstadoGasto.aprobado);
            gasto.setAutorizadoPorUsuario(autorizador);
            Gasto actualizado = gastoRepository.save(gasto);
            registrarCambioEstado(actualizado, autorizador, estadoAnterior, "aprobado", null);
            return ResponseEntity.ok(actualizado);
        }).orElse(ResponseEntity.notFound().build());
    }

    // 5. PANTALLA AUTORIZAR: Rechazar gasto (con motivo y trazabilidad del JWT)
    @PatchMapping("/{id}/rechazar")
    @Transactional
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

            EstadoGasto estadoAnterior = gasto.getEstado();
            gasto.setEstado(EstadoGasto.rechazado);
            gasto.setMotivoRechazo(motivo.trim());
            gasto.setRechazadoPorUsuario(rechazador);
            Gasto actualizado = gastoRepository.save(gasto);
            registrarCambioEstado(actualizado, rechazador, estadoAnterior, "rechazado", motivo.trim());
            return ResponseEntity.ok(actualizado);
        }).orElse(ResponseEntity.notFound().build());
    }

    // 6. PANTALLA PAGAR: Registrar pago realizado usando JWT (y recibo opcional en Supabase)
    @PatchMapping("/{id}/pagar")
    @Transactional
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

                EstadoGasto estadoAnterior = gasto.getEstado();
                if (archivoPago != null && !archivoPago.isEmpty()) {
                    String rutaPago = storageService.subirComprobante(archivoPago, "pagos");
                    gasto.setComprobantePagoPath(rutaPago);
                } else if (comprobantePagoPath != null && !comprobantePagoPath.isBlank()) {
                    gasto.setComprobantePagoPath(comprobantePagoPath);
                }

                gasto.setEstado(EstadoGasto.pagado);
                gasto.setPagadoPorUsuario(pagador);
                gasto.setFechaPago(LocalDateTime.now());

                Gasto actualizado = gastoRepository.save(gasto);
                registrarCambioEstado(actualizado, pagador, estadoAnterior, "pagado", null);
                return ResponseEntity.ok(actualizado);
            } catch (Exception e) {
                return ResponseEntity.internalServerError()
                        .body(Map.of("mensaje", "Error al registrar el pago: " + e.getMessage()));
            }
        }).orElse(ResponseEntity.notFound().build());
    }

    private void registrarCambioEstado(
            Gasto gasto,
            Usuario actor,
            EstadoGasto estadoAnterior,
            String estadoNuevo,
            String motivo) {
        GastoHistorial entry = new GastoHistorial();
        entry.setGastoId(gasto.getId());
        entry.setAccion(estadoNuevo);
        entry.setEstadoAnterior(estadoAnterior.name());
        entry.setEstadoNuevo(estadoNuevo);
        entry.setActorId(actor.getId());
        entry.setActorNombre(actor.getNombre() + " " + actor.getApellido());
        entry.setMotivo(motivo);
        historialRepository.save(entry);

        if (gasto.getUsuario() != null && !gasto.getUsuario().getId().equals(actor.getId())) {
            Notificacion notification = new Notificacion();
            notification.setUsuarioId(gasto.getUsuario().getId());
            notification.setGastoId(gasto.getId());
            notification.setTitulo("Actualización de tu gasto");
            notification.setMensaje("El gasto #" + gasto.getId() + " fue " + estadoNuevo + ".");
            notificacionRepository.save(notification);
        }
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

    private static class AggregateStats {
        private long count;
        private BigDecimal amount = BigDecimal.ZERO;

        private void add(long count, BigDecimal amount) {
            this.count += count;
            this.amount = this.amount.add(amount);
        }

        private long getCount() {
            return count;
        }

        private BigDecimal getAmount() {
            return amount;
        }

        private Map<String, Object> toMap(String state) {
            return Map.of("estado", state, "cantidad", count, "monto", amount);
        }
    }
}