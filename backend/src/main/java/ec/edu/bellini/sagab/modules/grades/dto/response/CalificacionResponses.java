package ec.edu.bellini.sagab.modules.grades.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class CalificacionResponses {
    private CalificacionResponses() {}

    public record NotaResponse(
            Long idCalificacion, Long idEstudiante, String estudiante,
            BigDecimal notaTarea, BigDecimal notaClase, BigDecimal notaExamen,
            BigDecimal promedio, boolean enRiesgo) {}

    /** Notas de un estudiante a través de todas sus materias/parciales — Portal Familiar. */
    public record NotaEstudianteResponse(
            Long idCalificacion, String materia, short parcial,
            BigDecimal notaTarea, BigDecimal notaClase, BigDecimal notaExamen,
            BigDecimal promedio, boolean enRiesgo) {}

    /** Fila de la búsqueda avanzada (ADMIN/DOCENTE): cruza estudiante, curso y materia. */
    public record NotaBusquedaResponse(
            Long idCalificacion, Long idEstudiante, String estudiante, String curso,
            String materia, short parcial,
            BigDecimal notaTarea, BigDecimal notaClase, BigDecimal notaExamen,
            BigDecimal promedio, boolean enRiesgo) {}

    public record ActividadNotaResponse(
            Long idEntrega, Long idTarea, String titulo, String estado,
            BigDecimal nota, BigDecimal puntaje, OffsetDateTime fechaRevision,
            boolean solicitudPendiente) {}

    public record LibroNotaResponse(
            Long idEstudiante, String estudiante, String curso, String paralelo,
            String materia, String periodo, short parcial,
            List<ActividadNotaResponse> actividades, BigDecimal promedio) {}

    public record SolicitudCambioResponse(
            Long idSolicitud, Long idEntrega, String actividad, String estudiante,
            String curso, String materia, short parcial,
            BigDecimal notaActual, BigDecimal notaSolicitada, String motivo,
            String estado, String solicitadoPor, OffsetDateTime solicitadoEn,
            String resueltoPor, OffsetDateTime resueltoEn, String respuesta) {}
}
