package ec.edu.bellini.sagab.modules.payments.controller;

import ec.edu.bellini.sagab.modules.payments.dto.request.FinanzasRequests;
import ec.edu.bellini.sagab.modules.payments.dto.response.FinanzasResponses;


import ec.edu.bellini.sagab.modules.payments.service.FinanzasService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/finanzas")
@Validated
public class FinanzasController {

    private final FinanzasService service;

    public FinanzasController(FinanzasService service) { this.service = service; }

    /** Estado de cuenta de un estudiante — ADMIN sin restricción, REPRESENTANTE solo sus representados. */
    @GetMapping("/estudiante/{idEstudiante}")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','REPRESENTANTE','ESTUDIANTE')")
    public List<FinanzasResponses.ObligacionResponse> porEstudiante(@PathVariable Long idEstudiante, Authentication auth) {
        return service.porEstudiante(idEstudiante, auth);
    }

    /** Drill-down de la tarjeta "Estudiantes en mora" del Dashboard — mismos roles que ya lo ven ahí
     * (DashboardController.resumen); REPRESENTANTE/ESTUDIANTE quedan fuera (datos de otros estudiantes). */
    @GetMapping("/mora")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','AUDITOR')")
    public List<FinanzasResponses.EstudianteMoraResponse> mora() {
        return service.listaMora();
    }

    /** Envía un recordatorio de pago o un mensaje privado a un estudiante en mora — mismos roles
     * que ven la tarjeta "Estudiantes en mora" del Dashboard y pueden actuar sobre ella. */
    @PostMapping("/mora/{idEstudiante}/comunicacion")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public void enviarComunicacionMora(@PathVariable Long idEstudiante,
            @Valid @RequestBody FinanzasRequests.ComunicacionMoraRequest req, Authentication auth) {
        service.enviarComunicacionMora(idEstudiante, req, auth);
    }

    @GetMapping("/pendientes")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public List<FinanzasResponses.ValorPendienteResponse> pendientes() {
        return service.valoresPendientes();
    }

    @PostMapping("/pendientes/{idEstudiante}/notificacion")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public ResponseEntity<Void> notificarPendiente(@PathVariable Long idEstudiante,
            @Valid @RequestBody FinanzasRequests.NotificacionValorPendienteRequest req) {
        service.notificarValoresPendientes(idEstudiante, req.mensaje());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pagos")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public FinanzasResponses.ObligacionResponse registrarPago(@Valid @RequestBody FinanzasRequests.PagoRequest req,
                                                          Authentication auth) {
        return service.registrarPago(req, auth);
    }

    /** Origina a mano la obligación de un estudiante para un rubro, sin esperar a que la familia pague primero. */
    @PostMapping("/obligaciones")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public FinanzasResponses.ObligacionResponse crearObligacion(@Valid @RequestBody FinanzasRequests.CrearObligacionRequest req) {
        return service.crearObligacion(req.idEstudiante(), req.idRubro());
    }

    /**
     * El estudiante o su representante suben comprobantes (mismo rol "familiar"); el admin únicamente
     * revisa. Se indica {@code idObligacion} (una obligación ya generada) o, si todavía no existe
     * ninguna para este estudiante, {@code idRubro} + {@code idEstudiante} (el motivo de pago) y el
     * backend genera la obligación del mes automáticamente — ver FinanzasService.
     */
    @PostMapping(value = "/pagos/transferencia", consumes = "multipart/form-data")
    @PreAuthorize("hasAnyRole('REPRESENTANTE','ESTUDIANTE')")
    public FinanzasResponses.PagoRevisionResponse subirComprobante(
            @RequestParam(required = false) Long idObligacion,
            @RequestParam(required = false) Long idEstudiante,
            @RequestParam(required = false) Integer idRubro,
            @RequestParam(required = false) @DecimalMin("0.01") @DecimalMax("999999.99") @Digits(integer=6, fraction=2) BigDecimal valorPagado,
            @RequestParam @NotBlank @Size(max = 60) String banco,
            @RequestParam @NotBlank @Size(max = 150) String asunto,
            @RequestParam @NotBlank @Size(max = 50) String numeroReferencia,
            @RequestParam LocalDate fechaPago,
            @RequestParam("comprobante") MultipartFile comprobante,
            Authentication auth) {
        return service.subirComprobante(idObligacion, idEstudiante, idRubro, valorPagado, banco, asunto,
                numeroReferencia, fechaPago, comprobante, auth);
    }

    /** Motivos de pago disponibles (rubros del año lectivo vigente) — selector del Portal Familiar. */
    @GetMapping("/rubros")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','REPRESENTANTE','ESTUDIANTE')")
    public List<FinanzasResponses.RubroResponse> rubros() {
        return service.rubrosDisponibles();
    }

    @GetMapping("/pagos/revision")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public List<FinanzasResponses.PagoRevisionResponse> colaRevision() {
        return service.colaRevision();
    }

    @PostMapping("/pagos/{idPago}/aprobar")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public FinanzasResponses.PagoRevisionResponse aprobar(@PathVariable Long idPago,
            @Valid @RequestBody(required = false) FinanzasRequests.RevisionPagoRequest req, Authentication auth) {
        return service.aprobar(idPago, req != null ? req.observaciones() : null, auth);
    }

    @PostMapping("/pagos/{idPago}/rechazar")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public FinanzasResponses.PagoRevisionResponse rechazar(@PathVariable Long idPago,
            @Valid @RequestBody(required = false) FinanzasRequests.RevisionPagoRequest req, Authentication auth) {
        return service.rechazar(idPago, req != null ? req.observaciones() : null, auth);
    }

    @GetMapping("/pagos/{idPago}/comprobante")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','REPRESENTANTE','ESTUDIANTE')")
    public ResponseEntity<Map<String, String>> urlComprobante(@PathVariable Long idPago, Authentication auth) {
        return ResponseEntity.ok(Map.of("url", service.urlDescargaComprobante(idPago, auth)));
    }
}
