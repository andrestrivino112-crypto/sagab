package ec.edu.bellini.sagab.modules.reports.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record ConsultaDashboardRequest(@Min(1) @Max(20) Integer limite) {
    public ConsultaDashboardRequest {
        limite = limite == null ? 5 : limite;
    }
}
