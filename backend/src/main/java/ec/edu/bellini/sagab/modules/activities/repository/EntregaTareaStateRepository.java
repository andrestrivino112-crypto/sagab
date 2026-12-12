package ec.edu.bellini.sagab.modules.activities.repository;

import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import java.util.NoSuchElementException;

/** Refresca también el primer nivel de Hibernate después de esperar un lock concurrente. */
@Repository
public class EntregaTareaStateRepository {
    @PersistenceContext private EntityManager em;
    public EntregaTarea bloquearActualizada(Long id) {
        EntregaTarea entrega = em.find(EntregaTarea.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (entrega == null) throw new NoSuchElementException("La entrega no existe");
        em.refresh(entrega, LockModeType.PESSIMISTIC_WRITE);
        return entrega;
    }
}
