package ec.edu.bellini.sagab.modules.evaluations.service;

import ec.edu.bellini.sagab.modules.evaluations.dto.request.ConsultaResultadosRequest;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.EvaluationResponses.Resultados;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.ResultadosPaginaResponse;
import ec.edu.bellini.sagab.modules.evaluations.repository.EvaluationResultsRepository;
import ec.edu.bellini.sagab.shared.dto.response.PaginaResponse;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class EvaluationResultsService {
    private final EvaluationAccess acceso;
    private final EvaluationResultsRepository resultados;

    public EvaluationResultsService(EvaluationAccess acceso, EvaluationResultsRepository resultados) {
        this.acceso = acceso;
        this.resultados = resultados;
    }

    public ResultadosPaginaResponse buscar(long id, ConsultaResultadosRequest consulta, Authentication auth) {
        acceso.paraGestion(id, auth, false);
        String estado = consulta.estado() == null ? "" : consulta.estado();
        long total = resultados.contar(id, consulta.q(), estado);
        var filas = resultados.filas(id, consulta.q(), estado, consulta.tamano(), (long) consulta.pagina() * consulta.tamano());
        return new ResultadosPaginaResponse(PaginaResponse.de(filas, consulta.pagina(), consulta.tamano(), total),
                resultados.totales(id), resultados.preguntas(id));
    }

    public Resultados completos(long id, Authentication auth) {
        var e = acceso.paraGestion(id, auth, false);
        if (e.getTarea() == null) return new Resultados(e.getTitulo(), List.of(), null, List.of(), Map.of());
        var totales = resultados.totales(id);
        return new Resultados(e.getTitulo(), resultados.filas(id, "", "", null, 0), totales.promedio(),
                resultados.preguntas(id), totales.distribucion());
    }
}
