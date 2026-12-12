package ec.edu.bellini.sagab.modules.notifications.dto.response;

import java.time.OffsetDateTime;

public final class MensajeResponses {
    private MensajeResponses() {}

    public record MensajeResponse(
            Long idMensaje, String asunto, String cuerpo, boolean esCircular,
            String remitente, OffsetDateTime enviadoEn, boolean leido) {}

    /** Fila de la pestaña "Enviados" — incluye cuántos de los destinatarios ya lo leyeron. */
    public record MensajeEnviadoResponse(
            Long idMensaje, String asunto, String cuerpo, boolean esCircular, OffsetDateTime enviadoEn,
            long totalDestinatarios, long leidos) {}
}
