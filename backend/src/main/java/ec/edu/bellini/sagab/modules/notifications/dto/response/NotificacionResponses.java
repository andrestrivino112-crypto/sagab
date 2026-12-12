package ec.edu.bellini.sagab.modules.notifications.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class NotificacionResponses {
    private NotificacionResponses() {}

    public record NotificacionResponse(
            Long idNotificacion,
            String tipo,
            String materia,
            BigDecimal calificacion,
            String mensaje,
            OffsetDateTime creadoEn,
            boolean leida) {}
}
