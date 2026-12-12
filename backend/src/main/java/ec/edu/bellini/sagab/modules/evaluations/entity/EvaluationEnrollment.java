package ec.edu.bellini.sagab.modules.evaluations.entity;

import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.OffsetDateTime;

/** Control del cierre de intentos; la nota oficial permanece únicamente en entrega_tarea. */
@Entity @Table(name="evaluacion_participante") @Getter @Setter
public class EvaluationEnrollment {
    @Id @Column(name="id_entrega") private Long id;
    @MapsId @OneToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="id_entrega") private EntregaTarea entrega;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="id_evaluacion") private Evaluation evaluacion;
    @Column(name="finalizado_en") private OffsetDateTime finalizadoEn;
}
