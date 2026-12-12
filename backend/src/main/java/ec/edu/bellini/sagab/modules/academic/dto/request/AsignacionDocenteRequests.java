package ec.edu.bellini.sagab.modules.academic.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class AsignacionDocenteRequests {
    private AsignacionDocenteRequests() {}

    public record CrearAsignacionesRequest(
            @NotNull Long idDocente,
            @NotEmpty @Size(max = 20) List<@NotNull Integer> idsMaterias,
            @NotNull Integer idParalelo,
            @NotNull Integer idPeriodo) {}

    public record EditarAsignacionRequest(
            @NotNull Long idDocente,
            @NotNull Integer idMateria,
            @NotNull Integer idParalelo,
            @NotNull Integer idPeriodo) {}
}
