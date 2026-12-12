package ec.edu.bellini.sagab.modules.calendar.dto.request;

import ec.edu.bellini.sagab.modules.calendar.entity.EventoCalendario;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

public final class CalendarioRequests {
    private CalendarioRequests() {}

    public record GuardarEventoRequest(
            @NotBlank @Size(max = 150) String titulo,
            @Size(max = 2000) String descripcion,
            @NotNull OffsetDateTime inicio,
            @NotNull OffsetDateTime fin,
            @Size(max = 180) String lugar,
            @NotNull EventoCalendario.Categoria categoria,
            @NotBlank @Pattern(regexp = "^#[0-9A-Fa-f]{6}$") String color,
            @NotNull EventoCalendario.Estado estado,
            OffsetDateTime publicarEn,
            @Size(max = 255) String adjuntoNombre,
            @Size(max = 500) @Pattern(regexp = "^https?://.*$", message = "El adjunto debe usar una URL http(s)") String adjuntoUrl) {}
}
