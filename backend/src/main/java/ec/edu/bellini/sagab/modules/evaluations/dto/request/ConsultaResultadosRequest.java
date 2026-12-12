package ec.edu.bellini.sagab.modules.evaluations.dto.request;

import jakarta.validation.constraints.*;

public record ConsultaResultadosRequest(@Size(max = 120) String q,
        @Pattern(regexp = "PENDIENTE|EN_CURSO|PENDIENTE_REVISION|CORREGIDO") String estado,
        @Min(0) Integer pagina, @Min(1) @Max(100) Integer tamano) {
    public ConsultaResultadosRequest {
        q = q == null ? "" : q.strip();
        pagina = pagina == null ? 0 : pagina;
        tamano = tamano == null ? 20 : tamano;
    }
}
