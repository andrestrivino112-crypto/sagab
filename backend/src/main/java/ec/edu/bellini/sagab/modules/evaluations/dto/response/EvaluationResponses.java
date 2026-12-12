package ec.edu.bellini.sagab.modules.evaluations.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import ec.edu.bellini.sagab.modules.evaluations.dto.EvaluationDtos.Tipo;
import ec.edu.bellini.sagab.modules.evaluations.dto.EvaluationDtos.Opcion;
import ec.edu.bellini.sagab.modules.evaluations.dto.EvaluationDtos.Pregunta;

public final class EvaluationResponses {
    private EvaluationResponses() {}

    public record Evaluacion(Long idEvaluacion, Long idAsignacion, Long idTarea, String titulo,
            String descripcion, String instrucciones, short parcial, OffsetDateTime apertura,
            OffsetDateTime cierre, int duracionMinutos, int intentosMaximos, boolean mezclarPreguntas,
            boolean mezclarOpciones, boolean mostrarCorrectas, String publicacionResultados,
            String estado, BigDecimal puntosTotales, List<Pregunta> preguntas, long revision) {}

    public record Resumen(Long idEvaluacion, Long idTarea, String titulo, String materia, String curso,
            short parcial, String estado, OffsetDateTime apertura, OffsetDateTime cierre,
            int duracionMinutos, int intentosMaximos, int intentosRealizados, Long idIntentoActivo,
            boolean finalizada, BigDecimal nota, String estadoResultado, Long idUltimoIntento) {}

    public record PreguntaAlumno(String id, Tipo tipo, String enunciado, String seccion, BigDecimal puntos,
            boolean obligatoria, String formula, Long idImagen, List<Opcion> opciones, List<Opcion> columnaDerecha) {}

    public record Intento(Long idIntento, Long idEvaluacion, String titulo, String instrucciones,
            int numero, int intentosMaximos, String estado, OffsetDateTime iniciadoEn,
            OffsetDateTime venceEn, OffsetDateTime servidorAhora, OffsetDateTime entregadoEn,
            long revision, List<PreguntaAlumno> preguntas, Map<String,List<String>> respuestas,
            Map<String,BigDecimal> puntos, List<String> pendientes, BigDecimal puntosTotales,
            BigDecimal puntosObtenidos, BigDecimal notaOficial, Map<String,List<String>> correctas,
            boolean finalizada) {}

    public record Resultado(Long idEstudiante, String estudiante, String estado, int intentos,
            Long idIntento, OffsetDateTime iniciadoEn, OffsetDateTime entregadoEn,
            Long segundosUtilizados, BigDecimal nota, int pendientes, List<Long> idsIntentos) {}

    public record EstadisticaPregunta(String idPregunta, String enunciado, int corregidas, int falladas) {}

    public record Resultados(String titulo, List<Resultado> estudiantes, BigDecimal promedio,
            List<EstadisticaPregunta> preguntas, Map<String,Long> distribucion) {}

    public record Archivo(Long idArchivo, String nombre, String mime, long bytes) {}
}
