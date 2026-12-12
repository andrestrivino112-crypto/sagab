package ec.edu.bellini.sagab.modules.evaluations.dto.request;

import jakarta.validation.constraints.*;

public record ConsultaEvaluacionesRequest(@Size(max = 150) String q, @Pattern(regexp = "BORRADOR|PUBLICADA") String estado,
                                           @Min(0) Integer pagina, @Min(1) @Max(50) Integer tamano) {
    public ConsultaEvaluacionesRequest {
        q = q == null ? "" : q.strip();
        pagina = pagina == null ? 0 : pagina;
        tamano = tamano == null ? 8 : tamano;
    }

    @AssertTrue(message = "El desplazamiento de página supera el rango admitido")
    public boolean isDesplazamientoValido() {
        return (long) pagina * tamano <= Integer.MAX_VALUE;
    }
}
