package ec.edu.bellini.sagab.modules.payments.controller;

import ec.edu.bellini.sagab.modules.payments.service.ReceiptAnalysisService;
import ec.edu.bellini.sagab.modules.payments.dto.response.ReceiptAnalysisResponses.Analysis;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/finanzas/analisis")
public class ReceiptAnalysisController {
    private final ReceiptAnalysisService service;
    public ReceiptAnalysisController(ReceiptAnalysisService service) { this.service=service; }
    @GetMapping("/{idPago}") @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','REPRESENTANTE','ESTUDIANTE')")
    public Analysis consultar(@PathVariable Long idPago,Authentication auth) { return service.consultar(idPago,auth); }
    @PostMapping("/{idPago}/reintentar") @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public void reintentar(@PathVariable Long idPago,Authentication auth) { service.reintentar(idPago,auth); }
}
