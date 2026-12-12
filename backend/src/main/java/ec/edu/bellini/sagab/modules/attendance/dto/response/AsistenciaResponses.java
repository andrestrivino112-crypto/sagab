package ec.edu.bellini.sagab.modules.attendance.dto.response;

import ec.edu.bellini.sagab.modules.attendance.entity.Asistencia;
import java.time.LocalDate;

public final class AsistenciaResponses {
    private AsistenciaResponses() {}

    public record RegistroResponse(LocalDate fecha, Asistencia.EstadoAsistencia estado, String justificacion) {}

    /** Fila del registro de un paralelo — a diferencia de RegistroResponse, incluye al estudiante. */
    public record RegistroParaleloResponse(Long idEstudiante, String estudiante,
                                           Asistencia.EstadoAsistencia estado, String justificacion) {}

    /** Fila del drill-down "Ausencias" del Dashboard — un registro de falta/atraso con su contexto completo. */
    public record ReporteAusenciaResponse(
            Long idAsistencia, Long idEstudiante, String estudiante, String curso, String paralelo,
            LocalDate fecha, String estado, String justificacion, String registradoPor) {}
}
