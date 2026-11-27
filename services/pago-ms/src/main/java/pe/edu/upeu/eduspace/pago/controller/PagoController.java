package pe.edu.upeu.eduspace.pago.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.edu.upeu.eduspace.pago.client.AlumnoContactoResponse;
import pe.edu.upeu.eduspace.pago.client.AlumnosClient;
import pe.edu.upeu.eduspace.pago.dto.*;
import pe.edu.upeu.eduspace.pago.entity.Comprobante;
import pe.edu.upeu.eduspace.pago.entity.Cuota;
import pe.edu.upeu.eduspace.pago.entity.MatriculaLocal;
import pe.edu.upeu.eduspace.pago.exception.ResourceNotFoundException;
import pe.edu.upeu.eduspace.pago.repository.ComprobanteRepository;
import pe.edu.upeu.eduspace.pago.repository.CuotaRepository;
import pe.edu.upeu.eduspace.pago.repository.MatriculaLocalRepository;
import pe.edu.upeu.eduspace.pago.service.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/pagos")
@RequiredArgsConstructor
@Tag(name = "Pagos y Cuotas", description = "Operaciones de cobro, estado de cuenta, cuotas y comprobantes")
public class PagoController {

    private final PagoService pagoService;
    private final PagoOnlineService pagoOnlineService;
    private final AnulacionService anulacionService;
    private final CreditoService creditoService;
    private final ComprobanteService comprobanteService;
    private final ComprobanteRepository comprobanteRepository;
    private final CuotaRepository cuotaRepository;
    private final MatriculaLocalRepository matriculaLocalRepository;
    private final pe.edu.upeu.eduspace.pago.repository.DescuentoAlumnoRepository descuentoAlumnoRepository;
    private final pe.edu.upeu.eduspace.pago.client.AlumnosGateway alumnosGateway;
    private final pe.edu.upeu.eduspace.pago.repository.PagoRepository pagoRepository;

    @PostMapping
    @Operation(summary = "Registrar cobro en ventanilla o presencial (CAJERO, ADMIN)")
    public ResponseEntity<PagoResponse> registrarPago(@Valid @RequestBody RegistrarPagoRequest req,
                                                     @AuthenticationPrincipal Jwt jwt,
                                                     org.springframework.security.core.Authentication auth) {
        Long usuarioId = pe.edu.upeu.eduspace.pago.security.UsuarioActual.id(jwt);
        // El administrador que no es cajero cobra sin caja abierta (la caja es del cajero).
        boolean esAdmin = auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        boolean esCajero = auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_CAJERO".equals(a.getAuthority()));
        boolean sinCaja = esAdmin && !esCajero;
        return ResponseEntity.status(HttpStatus.CREATED).body(pagoService.registrarPago(req, usuarioId, sinCaja));
    }

    @PostMapping("/online/mercadopago")
    @Operation(summary = "Pago de pensiones con Mercado Pago (APODERADO): devuelve la URL donde pagar; el aviso confirma el pago")
    public ResponseEntity<PagoOnlineService.PreferenciaVista> pagarOnlineMercadoPago(@Valid @RequestBody RegistrarPagoRequest req,
                                                                                     @AuthenticationPrincipal Jwt jwt) {
        Long usuarioId = pe.edu.upeu.eduspace.pago.security.UsuarioActual.id(jwt);
        return ResponseEntity.status(HttpStatus.CREATED).body(pagoOnlineService.pagarConMercadoPago(req, usuarioId));
    }

    /** Pensiones cobradas en nuestra pantalla: las cuotas a pagar y el token de MercadoPago.js (tarjeta o Yape). */
    public record PagoDirectoRequest(@Valid @jakarta.validation.constraints.NotNull RegistrarPagoRequest pago,
                                     @jakarta.validation.constraints.NotNull pe.edu.upeu.eduspace.pago.client.MercadoPagoClient.DatosCobro cobro) {}

    @PostMapping("/online/mercadopago/directo")
    @Operation(summary = "Pago de pensiones en nuestra pantalla con Mercado Pago (tarjeta o Yape) (APODERADO): el resultado es inmediato")
    public MatriculaPagoService.ResultadoMercadoPago pagarOnlineMercadoPagoDirecto(@Valid @RequestBody PagoDirectoRequest req,
                                                                                   @AuthenticationPrincipal Jwt jwt) {
        Long usuarioId = pe.edu.upeu.eduspace.pago.security.UsuarioActual.id(jwt);
        return pagoOnlineService.pagarDirecto(req.pago(), req.cobro(), usuarioId);
    }

    @PostMapping("/online/mercadopago/{id}/sincronizar")
    @Operation(summary = "Al volver de Mercado Pago: consulta una vez el resultado del pago (APODERADO, solo sus pagos)")
    public ResponseEntity<Void> sincronizarPagoMercadoPago(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        pagoOnlineService.sincronizarPension(id, pe.edu.upeu.eduspace.pago.security.UsuarioActual.id(jwt));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/online")
    @Operation(summary = "Pago en línea simulado desde la app (APODERADO)")
    public ResponseEntity<PagoResponse> pagarOnline(@Valid @RequestBody RegistrarPagoRequest req,
                                                   @AuthenticationPrincipal Jwt jwt) {
        Long usuarioId = pe.edu.upeu.eduspace.pago.security.UsuarioActual.id(jwt);
        return ResponseEntity.status(HttpStatus.CREATED).body(pagoOnlineService.pagarOnlineSimulado(req, usuarioId));
    }

    @GetMapping("/por-aprobar")
    @Operation(summary = "Pagos de apoderados esperando aprobación de caja (CAJERO, ADMIN)")
    public ResponseEntity<List<PagoResponse>> porAprobar() {
        return ResponseEntity.ok(pagoService.porAprobar());
    }

    @GetMapping("/por-aprobar/conteo")
    @Operation(summary = "Cuántos pagos de apoderados esperan aprobación (CAJERO, ADMIN)")
    public ResponseEntity<java.util.Map<String, Long>> conteoPorAprobar() {
        return ResponseEntity.ok(java.util.Map.of("pendientes", pagoService.contarPorAprobar()));
    }

    @PostMapping("/{id}/aprobar")
    @Operation(summary = "Aprobar el pago de un apoderado: confirma las cuotas y emite el comprobante (CAJERO, ADMIN)")
    public ResponseEntity<PagoResponse> aprobar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        Long usuarioId = pe.edu.upeu.eduspace.pago.security.UsuarioActual.id(jwt);
        return ResponseEntity.ok(pagoService.aprobar(id, usuarioId));
    }

    @PostMapping("/{id}/rechazar")
    @Operation(summary = "Rechazar el pago de un apoderado con un motivo (CAJERO, ADMIN)")
    public ResponseEntity<PagoResponse> rechazar(@PathVariable Long id,
                                                 @Valid @RequestBody AnularPagoRequest req,
                                                 @AuthenticationPrincipal Jwt jwt) {
        Long usuarioId = pe.edu.upeu.eduspace.pago.security.UsuarioActual.id(jwt);
        return ResponseEntity.ok(pagoService.rechazar(id, req.getMotivo(), usuarioId));
    }

    @GetMapping("/mias/pendientes")
    @Operation(summary = "Pagos del apoderado en revisión o rechazados (APODERADO)")
    public ResponseEntity<List<PagoResponse>> misPendientes(@AuthenticationPrincipal Jwt jwt) {
        Long usuarioId = pe.edu.upeu.eduspace.pago.security.UsuarioActual.id(jwt);
        return ResponseEntity.ok(pagoService.pendientesDelApoderado(usuarioId));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener detalle de pago por ID")
    public ResponseEntity<PagoResponse> obtenerPorId(@PathVariable Long id) {
        return ResponseEntity.ok(pagoService.obtenerPorId(id));
    }

    /** Una fila del historial: el pago confirmado y su comprobante (si aún no se emitió, se emite al descargarlo). */
    public record ComprobanteFila(Long pagoId, String numero, String tipo, BigDecimal total, LocalDateTime fecha, String medio,
                                  String referencia, String concepto) {}

    @GetMapping("/alumnos/{alumnoId}/comprobantes")
    @Operation(summary = "Pagos confirmados del alumno con su comprobante, del más reciente al más antiguo (personal; el APODERADO solo de sus hijos)")
    @Transactional(readOnly = true)
    public List<ComprobanteFila> comprobantesDelAlumno(@PathVariable Long alumnoId, @AuthenticationPrincipal Jwt jwt,
                                                       org.springframework.security.core.Authentication auth) {
        exigirAccesoAlAlumno(alumnoId, jwt, auth);
        return pagoRepository.findByAlumnoIdOrderByPagadoEnDesc(alumnoId).stream()
            .filter(p -> "CONFIRMADO".equals(p.getEstado()))
            .map(p -> {
                var c = comprobanteRepository.findByPagoId(p.getId()).orElse(null);
                String concepto = p.getDetalles().stream().map(d -> d.getCuota().getDescripcion())
                    .filter(java.util.Objects::nonNull).distinct().collect(java.util.stream.Collectors.joining(", "));
                String medio = p.getReferencia() != null && p.getReferencia().startsWith("Mercado Pago") ? "MERCADOPAGO" : p.getMedio();
                return new ComprobanteFila(p.getId(), c == null ? null : String.format("%s-%08d", c.getSerie(), c.getNumero()),
                    c == null ? (p.getTipoComprobante() == null ? "RECIBO" : p.getTipoComprobante()) : c.getTipo(),
                    p.getMontoTotal(), p.getPagadoEn(), medio, p.getReferencia(), concepto.isBlank() ? "Pago" : concepto);
            })
            .toList();
    }

    /** El personal (caja, secretaría, admin) ve todo; el apoderado, solo lo de sus hijos. */
    private void exigirAccesoAlAlumno(Long alumnoId, Jwt jwt, org.springframework.security.core.Authentication auth) {
        boolean personal = auth.getAuthorities().stream()
            .anyMatch(a -> java.util.Set.of("ROLE_ADMIN", "ROLE_SECRETARIA", "ROLE_CAJERO").contains(a.getAuthority()));
        if (personal) return;
        Long usuarioId = pe.edu.upeu.eduspace.pago.security.UsuarioActual.id(jwt);
        if (alumnosGateway.hijos(usuarioId).stream().noneMatch(h -> h.getAlumnoId().equals(alumnoId))) {
            throw new org.springframework.security.access.AccessDeniedException("Ese alumno no es tu hijo.");
        }
    }

    @GetMapping(value = "/{id}/comprobante/pdf", produces = org.springframework.http.MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Descargar el comprobante (voucher) en PDF de un pago confirmado (personal; el APODERADO solo los de sus hijos)")
    @Transactional
    public ResponseEntity<byte[]> descargarComprobante(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt,
                                                       org.springframework.security.core.Authentication auth) {
        pe.edu.upeu.eduspace.pago.entity.Pago pago = pagoRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado: " + id));
        exigirAccesoAlAlumno(pago.getAlumnoId(), jwt, auth);
        Comprobante c = comprobanteService.obtenerOEmitir(pago);
        String nombre = String.format("Comprobante-%s-%08d.pdf", c.getSerie(), c.getNumero());
        return ResponseEntity.ok()
            .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + nombre + "\"")
            .header(org.springframework.http.HttpHeaders.CACHE_CONTROL, "no-store")
            .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
            .body(comprobanteService.pdf(c));
    }

    @GetMapping("/{id}/comprobante")
    @Operation(summary = "Obtener comprobante emitido por pago ID")
    public ResponseEntity<ComprobanteResponse> obtenerComprobante(@PathVariable Long id) {
        Comprobante comp = comprobanteRepository.findByPagoId(id)
            .orElseThrow(() -> new ResourceNotFoundException("Comprobante no encontrado para el pago ID: " + id));
        return ResponseEntity.ok(comprobanteService.toResponse(comp));
    }

    @PatchMapping("/{id}/anular")
    @Operation(summary = "Anular un pago registrado (ADMIN)")
    public ResponseEntity<Void> anularPago(@PathVariable Long id,
                                          @Valid @RequestBody AnularPagoRequest req,
                                          @AuthenticationPrincipal Jwt jwt) {
        Long usuarioId = pe.edu.upeu.eduspace.pago.security.UsuarioActual.id(jwt);
        anulacionService.anularPago(id, req, usuarioId);
        return ResponseEntity.noContent().build();
    }

    /** Un descuento asignado a un alumno, con su nombre y valor (caja, secretaría y administración). */
    public record DescuentoDelAlumno(Long id, String nombre, String tipo, BigDecimal valor, String aplicaA, Long anioId, String motivo) {}

    @GetMapping("/alumnos/{alumnoId}/descuentos")
    @Operation(summary = "Descuentos vigentes del alumno, con su nombre y valor (CAJERO, SECRETARIA, ADMIN)")
    @Transactional(readOnly = true)
    public ResponseEntity<List<DescuentoDelAlumno>> descuentosDelAlumno(@PathVariable Long alumnoId) {
        return ResponseEntity.ok(descuentoAlumnoRepository.findVigentesDelAlumno(alumnoId).stream()
            .map(da -> new DescuentoDelAlumno(da.getId(), da.getDescuento().getNombre(), da.getDescuento().getTipo(),
                da.getDescuento().getValor(), da.getDescuento().getAplicaA(), da.getAnioId(), da.getMotivo()))
            .toList());
    }

    @GetMapping("/alumnos/{alumnoId}/estado-cuenta")
    @Operation(summary = "Consultar estado de cuenta completo del alumno con todas sus cuotas")
    @Transactional(readOnly = true)
    public ResponseEntity<EstadoCuentaResponse> estadoCuenta(@PathVariable Long alumnoId) {
        List<Cuota> cuotas = cuotaRepository.findByAlumnoIdOrderByFechaVencimientoAsc(alumnoId);
        List<MatriculaLocal> mats = matriculaLocalRepository.findByAlumnoId(alumnoId);

        String alumnoNombre = mats.isEmpty() ? "Alumno " + alumnoId : mats.get(0).getAlumnoNombre();
        String respNombre = mats.isEmpty() ? null : mats.get(0).getResponsableNombre();

        BigDecimal cobrado = BigDecimal.ZERO;
        BigDecimal pendiente = BigDecimal.ZERO;
        BigDecimal vencido = BigDecimal.ZERO;
        LocalDate hoy = LocalDate.now();

        List<CuotaResponse> cuotasResp = new ArrayList<>();
        for (Cuota c : cuotas) {
            long diasAtraso = c.getFechaVencimiento().isBefore(hoy) ? ChronoUnit.DAYS.between(c.getFechaVencimiento(), hoy) : 0;
            if ("PAGADA".equals(c.getEstado())) {
                cobrado = cobrado.add(c.getMontoTotal());
            } else if ("VENCIDA".equals(c.getEstado())) {
                vencido = vencido.add(c.getSaldo());
            } else if ("PENDIENTE".equals(c.getEstado()) || "PARCIAL".equals(c.getEstado())) {
                pendiente = pendiente.add(c.getSaldo());
            }

            cuotasResp.add(CuotaResponse.builder()
                .id(c.getId())
                .matriculaId(c.getMatricula() != null ? c.getMatricula().getMatriculaId() : null)
                .alumnoId(c.getAlumnoId())
                .anioId(c.getAnioId())
                .conceptoId(c.getConcepto().getId())
                .conceptoNombre(c.getConcepto().getNombre())
                .conceptoTipo(c.getConcepto().getTipo())
                .descripcion(c.getDescripcion())
                .numeroCuota(c.getNumeroCuota())
                .montoBase(c.getMontoBase())
                .descuento(c.getDescuento())
                .mora(c.getMora())
                .montoTotal(c.getMontoTotal())
                .saldo(c.getSaldo())
                .fechaVencimiento(c.getFechaVencimiento())
                .estado(c.getEstado())
                .diasAtraso(diasAtraso)
                .avisoEnviado(c.getAvisoEnviado())
                .build());
        }

        return ResponseEntity.ok(EstadoCuentaResponse.builder()
            .alumnoId(alumnoId)
            .alumnoNombre(alumnoNombre)
            .responsableNombre(respNombre)
            .totalCobrado(cobrado)
            .totalPendiente(pendiente)
            .totalVencido(vencido)
            .credito(creditoService.saldoDe(alumnoId))
            .cuotas(cuotasResp)
            .build());
    }

    @GetMapping("/cuotas")
    @Operation(summary = "Consulta paginada de cuotas por estado, sección o vencimiento")
    @Transactional(readOnly = true)
    public ResponseEntity<PageResponse<CuotaResponse>> listarCuotas(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Long alumnoId,
            @RequestParam(required = false) Long seccionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate vencimiento,
            Pageable pageable) {

        LocalDate hoy = LocalDate.now();
        var page = cuotaRepository.findCuotasFiltradas(estado, alumnoId, seccionId, vencimiento, pageable)
            .map(c -> CuotaResponse.builder()
                .id(c.getId())
                .matriculaId(c.getMatricula() != null ? c.getMatricula().getMatriculaId() : null)
                .alumnoId(c.getAlumnoId())
                .anioId(c.getAnioId())
                .conceptoId(c.getConcepto().getId())
                .conceptoNombre(c.getConcepto().getNombre())
                .conceptoTipo(c.getConcepto().getTipo())
                .descripcion(c.getDescripcion())
                .numeroCuota(c.getNumeroCuota())
                .montoBase(c.getMontoBase())
                .descuento(c.getDescuento())
                .mora(c.getMora())
                .montoTotal(c.getMontoTotal())
                .saldo(c.getSaldo())
                .fechaVencimiento(c.getFechaVencimiento())
                .estado(c.getEstado())
                .diasAtraso(c.getFechaVencimiento().isBefore(hoy) ? ChronoUnit.DAYS.between(c.getFechaVencimiento(), hoy) : 0)
                .avisoEnviado(c.getAvisoEnviado())
                .build());

        return ResponseEntity.ok(PageResponse.from(page));
    }

    @GetMapping("/morosos")
    @Operation(summary = "Reporte de morosidad agrupado por sección/grado")
    @Transactional(readOnly = true)
    public ResponseEntity<MorososResponse> morosos(@RequestParam(required = false) Long seccionId,
                                                  @RequestParam(required = false) Long gradoId,
                                                  @RequestParam(required = false) Long anioId) {
        List<MatriculaLocal> matriculas = seccionId != null ?
            matriculaLocalRepository.findBySeccionIdAndEstado(seccionId, "MATRICULADO") :
            matriculaLocalRepository.findAll();
        // Con anioId, solo los matriculados de ese año y sus cuotas de ese año (el resumen por periodo del Inicio).
        if (anioId != null) {
            matriculas = matriculas.stream().filter(m -> anioId.equals(m.getAnioId())).toList();
        }

        BigDecimal deudaTotal = BigDecimal.ZERO;
        List<MorososResponse.DetalleMoroso> morosos = new ArrayList<>();

        for (MatriculaLocal m : matriculas) {
            List<Cuota> vencidas = cuotaRepository.findDeudasVencidasByAlumnoId(m.getAlumnoId()).stream()
                .filter(c -> anioId == null || anioId.equals(c.getAnioId()))
                .toList();
            if (!vencidas.isEmpty()) {
                BigDecimal saldoAlumno = vencidas.stream().map(Cuota::getSaldo).reduce(BigDecimal.ZERO, BigDecimal::add);
                deudaTotal = deudaTotal.add(saldoAlumno);
                morosos.add(MorososResponse.DetalleMoroso.builder()
                    .alumnoId(m.getAlumnoId())
                    .alumnoNombre(m.getAlumnoNombre())
                    .matriculaId(m.getMatriculaId())
                    .responsableNombre(m.getResponsableNombre())
                    .saldoTotalVencido(saldoAlumno)
                    .cuotasVencidas(vencidas.size())
                    .build());
            }
        }

        return ResponseEntity.ok(MorososResponse.builder()
            .seccionId(seccionId)
            .gradoId(gradoId)
            .totalAlumnosMorosos((long) morosos.size())
            .totalDeudaAcumulada(deudaTotal)
            .listaMorosos(morosos)
            .build());
    }

    @GetMapping("/reportes/cobranza")
    @Operation(summary = "Reporte de recaudación y cobranza por periodo y medio de pago")
    public ResponseEntity<PageResponse<PagoResponse>> reporteCobranza(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime hasta,
            @RequestParam(required = false) String medio,
            Pageable pageable) {
        return ResponseEntity.ok(pagoService.listarCobranza(desde, hasta, medio, pageable));
    }

    @GetMapping("/mias/cuotas")
    @Operation(summary = "Consultar cuotas de los hijos del apoderado autenticado")
    @Transactional(readOnly = true)
    public ResponseEntity<List<CuotaResponse>> misCuotas(@AuthenticationPrincipal Jwt jwt) {
        Long usuarioId = pe.edu.upeu.eduspace.pago.security.UsuarioActual.id(jwt);
        List<AlumnoContactoResponse.HijoResumen> hijos = alumnosGateway.hijos(usuarioId);

        List<CuotaResponse> resultado = new ArrayList<>();
        LocalDate hoy = LocalDate.now();

        for (AlumnoContactoResponse.HijoResumen hijo : hijos) {
            List<Cuota> cuotas = cuotaRepository.findByAlumnoIdOrderByFechaVencimientoAsc(hijo.getAlumnoId());
            for (Cuota c : cuotas) {
                resultado.add(CuotaResponse.builder()
                    .id(c.getId())
                    .matriculaId(c.getMatricula() != null ? c.getMatricula().getMatriculaId() : null)
                    .alumnoId(c.getAlumnoId())
                    .anioId(c.getAnioId())
                    .conceptoId(c.getConcepto().getId())
                    .conceptoNombre(c.getConcepto().getNombre())
                    .conceptoTipo(c.getConcepto().getTipo())
                    .descripcion(c.getDescripcion())
                    .numeroCuota(c.getNumeroCuota())
                    .montoBase(c.getMontoBase())
                    .descuento(c.getDescuento())
                    .mora(c.getMora())
                    .montoTotal(c.getMontoTotal())
                    .saldo(c.getSaldo())
                    .fechaVencimiento(c.getFechaVencimiento())
                    .estado(c.getEstado())
                    .diasAtraso(c.getFechaVencimiento().isBefore(hoy) ? ChronoUnit.DAYS.between(c.getFechaVencimiento(), hoy) : 0)
                    .avisoEnviado(c.getAvisoEnviado())
                    .build());
            }
        }
        return ResponseEntity.ok(resultado);
    }
}
