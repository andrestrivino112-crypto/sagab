package ec.edu.bellini.sagab.modules.activities.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class TareaResponses {
    private TareaResponses() {}

    public record TareaResponse(
            Long idTarea, String titulo, String descripcion, OffsetDateTime fechaLimite,
            short parcial, BigDecimal puntaje, String materia, String curso, OffsetDateTime creadoEn,
            boolean evaluacion) {}

    public record EntregaResponse(
            Long idEntrega, Long idTarea, String tituloTarea, String materia, String curso,
            OffsetDateTime fechaLimite, short parcial, BigDecimal puntaje, Long idEstudiante, String estudiante,
            String estado, String archivoNombreOriginal, OffsetDateTime fechaEntrega,
            String observacionDocente, BigDecimal nota, boolean evaluacion) {}

    /** Material de apoyo adjunto a la tarea (no a la entrega) — guías, imágenes de referencia, etc. */
    public record AdjuntoTareaResponse(
            Long idAdjunto, String nombre, String archivoNombreOriginal, String archivoMimeType,
            Long archivoTamanoBytes, OffsetDateTime creadoEn) {}
}
