package ec.edu.bellini.sagab.modules.evaluations.service;

import ec.edu.bellini.sagab.modules.evaluations.entity.Evaluation;
import ec.edu.bellini.sagab.modules.evaluations.integration.EvaluationAcademicBridge;
import ec.edu.bellini.sagab.modules.evaluations.repository.EvaluationRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import java.util.NoSuchElementException;

@Component
public class EvaluationAccess {
    private final EvaluationRepository evaluaciones;
    private final EvaluationAcademicBridge academico;

    public EvaluationAccess(EvaluationRepository evaluaciones, EvaluationAcademicBridge academico) {
        this.evaluaciones = evaluaciones;
        this.academico = academico;
    }

    public Evaluation paraGestion(long id, Authentication auth, boolean bloquear) {
        var encontrada = bloquear ? evaluaciones.bloquear(id) : evaluaciones.findById(id);
        var evaluacion = encontrada.orElseThrow(() -> new NoSuchElementException("La evaluación no está disponible"));
        academico.exigirGestion(evaluacion.getAsignacion(), auth);
        return evaluacion;
    }
}
