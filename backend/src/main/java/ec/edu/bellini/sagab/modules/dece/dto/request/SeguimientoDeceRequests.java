package ec.edu.bellini.sagab.modules.dece.dto.request;

import ec.edu.bellini.sagab.modules.dece.entity.SeguimientoDece;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public final class SeguimientoDeceRequests {
    private SeguimientoDeceRequests() {}

    public record CrearRequest(
            @NotNull Long idEstudiante,
            @PastOrPresent LocalDate fechaInicio,
            @NotNull SeguimientoDece.EstadoSeguimiento estado,
            @Size(max = 2000) String observacion) {}

    public record EditarRequest(
            @NotNull @PastOrPresent LocalDate fechaInicio,
            @NotNull SeguimientoDece.EstadoSeguimiento estado,
            @Size(max = 2000) String observacion) {}

    public record EnviarMensajeRequest(
            @NotBlank @Size(max = 150) String asunto,
            @NotBlank @Size(max = 10000) String cuerpo) {}
}
