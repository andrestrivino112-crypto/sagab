package ec.edu.bellini.sagab.modules.reports.controller;

import ec.edu.bellini.sagab.modules.reports.dto.request.ConsultaDashboardRequest;
import ec.edu.bellini.sagab.modules.reports.dto.response.DashboardResponses;

import ec.edu.bellini.sagab.modules.reports.service.DashboardService;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService service;

    public DashboardController(DashboardService service) { this.service = service; }

    /** REPRESENTANTE tiene su propio Portal Familiar, no esta pantalla. */
    @GetMapping("/resumen")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE','AUDITOR')")
    public DashboardResponses.ResumenDashboard resumen(Authentication auth) {
        return service.resumen(auth);
    }

    /** Drill-down de la tarjeta "Promedio institucional": desglose por curso/paralelo/materia/docente/año. */
    @GetMapping("/promedio")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','AUDITOR')")
    public DashboardResponses.PromedioDetalle promedio() {
        return service.promedioDetalle();
    }

    @GetMapping("/administrativo")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public DashboardResponses.ResumenAdministrativo administrativo(Authentication auth,
            @Valid @ModelAttribute ConsultaDashboardRequest consulta) {
        return service.administrativo(auth, consulta);
    }

}
