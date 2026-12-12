package ec.edu.bellini.sagab.modules.resources.dto.response;

import java.time.OffsetDateTime;

public final class RecursoAcademicoResponses {
    private RecursoAcademicoResponses() {}

    public record RecursoResponse(
            Long idRecurso, String tipo, String nombre, String descripcion, Short semana,
            String urlExterna, String archivoNombreOriginal, String archivoMimeType, Long archivoTamanoBytes,
            String materia, String curso, String paralelo, String docente,
            String autor, OffsetDateTime creadoEn, OffsetDateTime fechaLimite) {}
}
