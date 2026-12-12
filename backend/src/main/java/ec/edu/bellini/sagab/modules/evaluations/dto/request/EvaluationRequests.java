package ec.edu.bellini.sagab.modules.evaluations.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ec.edu.bellini.sagab.modules.evaluations.dto.EvaluationDtos.Pregunta;

public final class EvaluationRequests {
    private EvaluationRequests() {}

    public record Guardar(@NotNull Long idAsignacion, @NotBlank @Size(max=150) String titulo,
            @Size(max=1000) String descripcion, @Size(max=4000) String instrucciones,
            @Min(1) @Max(3) short parcial, @NotNull OffsetDateTime apertura, @NotNull OffsetDateTime cierre,
            @Min(1) @Max(240) int duracionMinutos, @Min(1) @Max(5) int intentosMaximos,
            boolean mezclarPreguntas, boolean mezclarOpciones, boolean mostrarCorrectas,
            @NotBlank @Pattern(regexp="INMEDIATO|AL_CIERRE|MANUAL") String publicacionResultados,
            @NotNull @Size(max=100) List<@Valid Pregunta> preguntas, @Min(0) long revision) {}

    public record Iniciar(@NotNull UUID solicitud) {}

    public record Respuestas(@Min(0) long revision,
            @NotNull @Size(max=100) Map<@Size(max=64) String, @NotNull @Size(max=30) List<@NotNull @Size(max=5000) String>> respuestas) {}

    public record Revisar(@NotNull @Size(max=100) Map<@Size(max=64) String,
            @NotNull @DecimalMin("0") @DecimalMax("999.99") @Digits(integer=3,fraction=2) BigDecimal> puntos,
            @Size(max=500) String observacion) {}
}
