package ec.edu.bellini.sagab.modules.virtualclassrooms.dto.request;

import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;

public final class AulaVirtualRequests {
    private AulaVirtualRequests() {}

    public record GuardarClaseRequest(@NotNull @Positive Long idAsignacion,
            @NotBlank @Size(max = 150) String titulo, @Size(max = 2000) String descripcion,
            @NotNull OffsetDateTime inicio, @NotNull OffsetDateTime fin, @PositiveOrZero Long version) {}

    public record VersionRequest(@NotNull @PositiveOrZero Long version) {}

    public record ActividadRequest(@NotBlank @Size(max = 2000) String actividadPosterior) {}
}
