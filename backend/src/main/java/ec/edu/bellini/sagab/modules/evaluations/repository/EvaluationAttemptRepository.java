package ec.edu.bellini.sagab.modules.evaluations.repository;

import ec.edu.bellini.sagab.modules.evaluations.entity.EvaluationAttempt;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import java.time.OffsetDateTime;
import java.util.*;

public interface EvaluationAttemptRepository extends JpaRepository<EvaluationAttempt,Long> {
    List<EvaluationAttempt> findByEntregaIdOrderByNumeroAsc(Long idEntrega);
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select i from EvaluationAttempt i where i.id=:id")
    Optional<EvaluationAttempt> bloquear(@Param("id") Long id);
    @Query("select i.id from EvaluationAttempt i where i.estado='EN_CURSO' and i.venceEn<=:ahora order by i.venceEn")
    List<Long> vencidos(@Param("ahora") OffsetDateTime ahora, Pageable pagina);
}
