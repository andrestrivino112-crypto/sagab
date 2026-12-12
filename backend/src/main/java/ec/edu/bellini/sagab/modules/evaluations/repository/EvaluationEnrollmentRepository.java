package ec.edu.bellini.sagab.modules.evaluations.repository;

import ec.edu.bellini.sagab.modules.evaluations.entity.EvaluationEnrollment;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import java.time.OffsetDateTime;
import java.util.*;

public interface EvaluationEnrollmentRepository extends JpaRepository<EvaluationEnrollment,Long> {
    List<EvaluationEnrollment> findByEvaluacionId(Long idEvaluacion);
    @Query("select p.id from EvaluationEnrollment p where p.evaluacion.cierre<=:ahora and "
        + "(p.finalizadoEn is null or (p.entrega.nota is null and "
        + "(p.evaluacion.publicacionResultados<>'MANUAL' or p.evaluacion.resultadosPublicados=true) "
        + "and exists (select i.id from EvaluationAttempt i where i.entrega.id=p.id and i.estado='CORREGIDO') "
        + "and not exists (select j.id from EvaluationAttempt j where j.entrega.id=p.id and j.estado<>'CORREGIDO'))) order by p.id")
    List<Long> porCerrar(@Param("ahora") OffsetDateTime ahora, Pageable pagina);
}
