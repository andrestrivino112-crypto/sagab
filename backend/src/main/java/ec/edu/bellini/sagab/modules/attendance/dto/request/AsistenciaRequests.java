package ec.edu.bellini.sagab.modules.attendance.dto.request;

import ec.edu.bellini.sagab.modules.attendance.entity.Asistencia;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public final class AsistenciaRequests {
    private AsistenciaRequests() {}

    public record MarcaRequest(@NotNull Long idEstudiante,
                               @NotNull Asistencia.EstadoAsistencia estado,
                               @Size(max = 300) String justificacion) {}

    /** {@code @Valid} en marcas es necesario para que Bean Validation aplique las restricciones de
     * cada MarcaRequest (idEstudiante/estado no nulos) — sin él, @NotEmpty solo valida que la lista
     * no esté vacía y una marca incompleta llegaría sin rechazo hasta el guardado en BD. */
    public record RegistroDiarioRequest(@NotNull Integer idParalelo,
                                        LocalDate fecha,
                                        @NotEmpty @Size(max = 45) @Valid List<MarcaRequest> marcas) {}
}
