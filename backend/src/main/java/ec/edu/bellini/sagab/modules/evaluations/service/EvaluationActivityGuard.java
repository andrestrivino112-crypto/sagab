package ec.edu.bellini.sagab.modules.evaluations.service;

import ec.edu.bellini.sagab.modules.evaluations.repository.EvaluationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Collection;
import java.util.Set;

@Service
public class EvaluationActivityGuard {
    private final EvaluationRepository evaluaciones;
    public EvaluationActivityGuard(EvaluationRepository evaluaciones) { this.evaluaciones=evaluaciones; }
    @Transactional(readOnly=true)
    public boolean esEvaluacion(Long idTarea) { return evaluaciones.existsByTareaId(idTarea); }
    @Transactional(readOnly=true)
    public Set<Long> idsTareasEvaluacion(Collection<Long> ids) {
        return ids.isEmpty() ? Set.of() : evaluaciones.idsTareas(ids);
    }
    @Transactional(readOnly=true)
    public void exigirActividadTradicional(Long idTarea) {
        if (evaluaciones.existsByTareaId(idTarea)) {
            throw new IllegalArgumentException("Esta actividad se gestiona desde Evaluaciones");
        }
    }
}
