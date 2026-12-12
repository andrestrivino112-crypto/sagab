package ec.edu.bellini.sagab.modules.payments.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class PaymentAutomationRequests {
    private PaymentAutomationRequests() {}

    public record PolicyRequest(Long id, @NotNull Integer idPeriodo, @NotNull Integer idRubro,
            @NotNull @DecimalMin("0") @Digits(integer=6,fraction=2) BigDecimal valorBase,
            @NotNull LocalDate mesInicio, @NotNull LocalDate mesFin,
            @Min(1) @Max(31) int diaVencimiento, @Min(0) @Max(30) int diasRecordatorio,
            boolean automatica) {}

    public record BenefitRequest(@NotNull Long idPolitica, @NotNull Long idEstudiante,
            @NotNull @Pattern(regexp="BECA|DESCUENTO") String categoria,
            @NotNull @Pattern(regexp="FIJO|PORCENTAJE") String tipo,
            @NotNull @DecimalMin("0") @Digits(integer=6,fraction=2) BigDecimal valor,
            @NotNull LocalDate mesInicio, @NotNull LocalDate mesFin) {}

    public record GenerateRequest(@NotNull Long idPolitica, @NotNull LocalDate mes) {}

    public record ReviewRequest(boolean confirmar, @Size(max=500) String observaciones) {}

    public record ReconcileRequest(@NotNull Long idObligacion, Long idPago) {}

    public record RetryJobRequest(@NotBlank @Size(max=100) String clave) {}

    public record PreferencesRequest(boolean estudiante, boolean representante, boolean admin, boolean superAdmin) {}
}
