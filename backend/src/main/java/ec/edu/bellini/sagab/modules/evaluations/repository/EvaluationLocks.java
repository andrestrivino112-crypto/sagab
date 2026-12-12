package ec.edu.bellini.sagab.modules.evaluations.repository;

import ec.edu.bellini.sagab.modules.evaluations.entity.EvaluationAttempt;
import ec.edu.bellini.sagab.modules.evaluations.entity.EvaluationEnrollment;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import java.util.NoSuchElementException;

@Repository
public class EvaluationLocks {
    @PersistenceContext private EntityManager em;
    public EvaluationAttempt bloquearIntento(Long id) {
        // No elevar primero el lock sobre una versión que pudo quedar obsoleta mientras
        // esperábamos la entrega: refresh toma el lock y reemplaza la instantánea completa.
        EvaluationAttempt intento = em.find(EvaluationAttempt.class, id);
        if (intento == null) throw new NoSuchElementException("El intento no está disponible");
        em.refresh(intento, LockModeType.PESSIMISTIC_WRITE);
        return intento;
    }
    public void refrescarParticipante(EvaluationEnrollment participante) {
        em.refresh(participante);
    }
}
