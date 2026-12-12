package ec.edu.bellini.sagab.modules.dece.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public final class SeguimientoDeceResponses {
    private SeguimientoDeceResponses() {}

    public record BusquedaEstudianteResponse(
            Long idEstudiante, String codigo, String estudiante, String curso, String paralelo,
            String email, boolean enSeguimiento, Long idSeguimiento) {}

    public record SeguimientoResponse(
            Long idSeguimiento, Long idEstudiante, String codigo, String estudiante,
            String cedula, String email, LocalDate fechaNacimiento, String genero, String telefono,
            String tipoSangre, String condicionMedica, String contactoEmergencia,
            String curso, String paralelo, BigDecimal promedioGeneral, long totalCalificaciones,
            long ausenciasInjustificadas, LocalDate fechaInicio, String estado, String observacion,
            String registradoPor, OffsetDateTime creadoEn, OffsetDateTime actualizadoEn) {}

    public record HistorialResponse(
            Long idHistorial, String estadoAnterior, String estadoNuevo, String observacion,
            String cambiadoPor, OffsetDateTime cambiadoEn) {}

    public record MensajeHistorialResponse(
            Long idMensaje, String asunto, String cuerpo, String remitente,
            OffsetDateTime enviadoEn, OffsetDateTime leidoEn, boolean leido) {}
}
