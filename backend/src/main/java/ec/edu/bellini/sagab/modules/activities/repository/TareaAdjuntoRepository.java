package ec.edu.bellini.sagab.modules.activities.repository;

import ec.edu.bellini.sagab.modules.activities.entity.TareaAdjunto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TareaAdjuntoRepository extends JpaRepository<TareaAdjunto, Long> {
    List<TareaAdjunto> findByTareaIdOrderByCreadoEnDesc(Long idTarea);
    List<TareaAdjunto> findByTareaIdIn(List<Long> idsTareas);
}
