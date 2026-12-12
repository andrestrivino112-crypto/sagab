package ec.edu.bellini.sagab.modules.calendar.dto.response;

import java.time.OffsetDateTime;
import java.util.List;

public final class CalendarioResponses {
    private CalendarioResponses() {}

    public record AdjuntoResponse(Long idAdjunto, String nombre, String url) {}

    public record CalendarioItemResponse(
            String id, Long idEvento, String tipo, String titulo, String descripcion,
            OffsetDateTime inicio, OffsetDateTime fin, String lugar, String categoria,
            String color, String estado, OffsetDateTime publicarEn, String creador, OffsetDateTime creadoEn,
            String materia, String docente, Long idRelacionado, String rutaRelacionada,
            List<AdjuntoResponse> adjuntos) {}
}
