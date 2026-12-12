package ec.edu.bellini.sagab.modules.evaluations.dto.response;

import ec.edu.bellini.sagab.modules.evaluations.dto.response.EvaluationResponses.PreguntaAlumno;
import java.math.BigDecimal;
import java.util.List;

public record HojaEvaluacionResponse(String titulo, String materia, String curso, String instrucciones,
        int duracion, BigDecimal puntos, List<PreguntaAlumno> preguntas) {}
