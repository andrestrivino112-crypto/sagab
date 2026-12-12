package ec.edu.bellini.sagab.modules.evaluations.repository;

import ec.edu.bellini.sagab.modules.evaluations.entity.Evaluation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface EvaluationRepository extends JpaRepository<Evaluation,Long> {
    boolean existsByTareaId(Long idTarea);
    @Query("select e.tarea.id from Evaluation e where e.tarea.id in :ids")
    Set<Long> idsTareas(@Param("ids") Collection<Long> ids);
    List<Evaluation> findByAsignacionIdOrderByCreadoEnDesc(Long idAsignacion);
    @Query("""
            select e from Evaluation e where e.asignacion.id = :asignacion
              and (:estado is null or e.estado = :estado)
              and locate(lower(:q), lower(e.titulo)) > 0
            order by e.creadoEn desc, e.id desc
            """)
    Page<Evaluation> buscar(@Param("asignacion") long asignacion, @Param("q") String q,
                            @Param("estado") String estado, Pageable pagina);

    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select e from Evaluation e where e.id=:id")
    Optional<Evaluation> bloquear(@Param("id") Long id);
    @Query("select e from Evaluation e where e.estado='PUBLICADA' and e.asignacion.paralelo.id=:paralelo order by e.apertura desc")
    List<Evaluation> paraParalelo(@Param("paralelo") Integer paralelo);
}
