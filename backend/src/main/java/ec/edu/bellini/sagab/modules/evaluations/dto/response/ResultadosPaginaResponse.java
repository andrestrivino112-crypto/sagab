package ec.edu.bellini.sagab.modules.evaluations.dto.response;

import ec.edu.bellini.sagab.modules.evaluations.dto.response.EvaluationResponses.EstadisticaPregunta;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.EvaluationResponses.Resultado;
import ec.edu.bellini.sagab.shared.dto.response.PaginaResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record ResultadosPaginaResponse(PaginaResponse<Resultado> filas, Totales totales, List<EstadisticaPregunta> preguntas) {
    public record Totales(long estudiantes, long pendientes, BigDecimal promedio, Map<String, Long> distribucion) {}
}
