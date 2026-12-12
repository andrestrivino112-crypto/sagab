package ec.edu.bellini.sagab.modules.grades.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public final class CalificacionRequests {
    private CalificacionRequests() {}

    public record NotaRequest(
            @NotNull Long idEstudiante,
            @NotNull @DecimalMin("0.0") @DecimalMax("10.0") BigDecimal notaTarea,
            @NotNull @DecimalMin("0.0") @DecimalMax("10.0") BigDecimal notaClase,
            @NotNull @DecimalMin("0.0") @DecimalMax("10.0") BigDecimal notaExamen,
            @Size(max = 250) String observacion) {}

    /** {@code @Valid} en notas es necesario para que Bean Validation aplique las restricciones de
     * cada NotaRequest (rango 0-10, etc.) — sin él, @NotEmpty solo valida que la lista no esté
     * vacía y los valores de cada nota quedarían sin validar. */
    public record RegistroMasivoRequest(
            @NotNull Long idAsignacion,
            @Min(1) @Max(3) short parcial,
            @NotEmpty @Valid List<NotaRequest> notas) {}

    public record CrearSolicitudCambioRequest(
            @NotNull Long idEntrega,
            @NotNull @DecimalMin("1.0") @DecimalMax("10.0") @Digits(integer = 2, fraction = 2)
            BigDecimal notaSolicitada,
            @NotBlank @Size(min = 10, max = 500) String motivo) {}

    public record ResolverSolicitudCambioRequest(
            @NotBlank @Pattern(regexp = "APROBAR|RECHAZAR") String decision,
            @Size(max = 500) String respuesta) {}
}
