package ec.edu.bellini.sagab.modules.payments.controller;

import ec.edu.bellini.sagab.modules.payments.dto.request.PaymentAutomationRequests.*;
import ec.edu.bellini.sagab.modules.payments.dto.response.PaymentAutomationResponses.*;
import ec.edu.bellini.sagab.modules.payments.service.PaymentAutomationService;
import ec.edu.bellini.sagab.modules.payments.service.PaymentJobsService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/finanzas/automatizacion")
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
public class PaymentAutomationController {
    private final PaymentAutomationService service;
    private final PaymentJobsService jobs;
    public PaymentAutomationController(PaymentAutomationService service,PaymentJobsService jobs) { this.service=service;this.jobs=jobs; }
    @GetMapping("/operacion") public List<JobStatus> jobs(Authentication a) { return jobs.estados(a); }
    @PostMapping("/operacion/reintentar") public void retry(@Valid @RequestBody RetryJobRequest r,Authentication a) { jobs.reintentar(r.clave(),a); }
    @GetMapping("/politicas") public List<Policy> policies(Authentication a) { return service.policies(a); }
    @PostMapping("/politicas") public Policy policy(@Valid @RequestBody PolicyRequest r,Authentication a) { return service.savePolicy(r,a); }
    @GetMapping("/beneficios") public List<Benefit> benefits(@RequestParam long idPolitica,Authentication a) { return service.benefits(idPolitica,a); }
    @PostMapping("/beneficios") public void benefit(@Valid @RequestBody BenefitRequest r,Authentication a) { service.saveBenefit(r,a); }
    @PostMapping("/generar") public Generation generate(@Valid @RequestBody GenerateRequest r,Authentication a) { return service.generate(r,a); }
    @PostMapping(value="/importaciones",consumes="multipart/form-data")
    public ImportResult importCsv(@RequestParam String aliasCuenta,@RequestParam MultipartFile archivo,Authentication a) { return service.importCsv(aliasCuenta,archivo,a); }
    @GetMapping("/movimientos") public List<Movement> movements(Authentication a) { return service.movements(a); }
    @PostMapping("/movimientos/{id}/revisar") public Movement review(@PathVariable long id,@Valid @RequestBody ReviewRequest r,Authentication a) { return service.review(id,r,a); }
    @PostMapping("/movimientos/{id}/conciliar") public Reconciliation reconcile(@PathVariable long id,@Valid @RequestBody ReconcileRequest r,Authentication a) { return service.reconcile(id,r,a); }
    @GetMapping("/tendencias") public Analytics analytics(@RequestParam LocalDate desde,@RequestParam LocalDate hasta,Authentication a) { return service.analytics(desde,hasta,a); }
    @GetMapping("/resumen") public Summary summary(@RequestParam LocalDate desde,@RequestParam LocalDate hasta,Authentication a) { return service.summary(desde,hasta,a); }
    @GetMapping("/preferencias") public PreferencesResponse preferences(Authentication a) { return service.preferences(a); }
    @PostMapping("/preferencias") public PreferencesResponse preferences(@Valid @RequestBody PreferencesRequest r,Authentication a) { return service.preferences(r,a); }
    @GetMapping("/capacidades") public Capabilities capabilities(Authentication a) { return service.capabilities(a); }
}
