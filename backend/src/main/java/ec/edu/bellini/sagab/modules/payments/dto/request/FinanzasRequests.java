package ec.edu.bellini.sagab.modules.payments.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public final class FinanzasRequests {
    private FinanzasRequests() {}

    public record PagoRequest(
            @NotNull Long idObligacion,
            @NotNull @DecimalMin("0.01") @DecimalMax("999999.99")
            @Digits(integer = 6, fraction = 2) BigDecimal valorPagado,
            @Pattern(regexp = "EFECTIVO|TRANSFERENCIA|CHEQUE|TARJETA",
                     message = "metodo debe ser EFECTIVO, TRANSFERENCIA, CHEQUE o TARJETA")
            String metodo,
            @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9:_-]{8,100}") String claveIdempotencia) {
        public PagoRequest(Long idObligacion, BigDecimal valorPagado, String metodo) {
            this(idObligacion, valorPagado, metodo, null);
        }
    }

    public record RevisionPagoRequest(@Size(max = 500) String observaciones) {}

    /** ADMIN origina a mano la obligación del mes en curso de un estudiante para un rubro — mismo
     * mecanismo que ya usa subirComprobante() cuando la familia paga un rubro sin obligación previa. */
    public record CrearObligacionRequest(@NotNull Long idEstudiante, @NotNull Integer idRubro) {}

    /** Canal por el que se envía la comunicación desde el drill-down de mora. */
    public enum CanalComunicacion { RECORDATORIO, NOTIFICACION, MENSAJE_INTERNO, EMAIL }

    /** {@code asunto} solo se usa para EMAIL y MENSAJE_INTERNO; se ignora en los otros canales. */
    public record ComunicacionMoraRequest(
            @NotNull CanalComunicacion canal,
            @Size(max = 150) String asunto,
            @NotBlank @Size(max = 500) String mensaje) {}

    public record NotificacionValorPendienteRequest(
            @NotBlank @Size(max = 500) String mensaje) {}
}
