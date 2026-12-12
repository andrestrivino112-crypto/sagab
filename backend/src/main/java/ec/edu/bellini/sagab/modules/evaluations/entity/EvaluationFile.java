package ec.edu.bellini.sagab.modules.evaluations.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="evaluacion_archivo") @Getter @Setter
public class EvaluationFile {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="id_archivo") private Long id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="id_evaluacion") private Evaluation evaluacion;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="id_intento") private EvaluationAttempt intento;
    @Column(name="id_pregunta",length=64) private String idPregunta;
    @Column(nullable=false,length=500) private String clave;
    @Column(nullable=false,length=255) private String nombre;
    @Column(nullable=false,length=100) private String mime;
    @Column(nullable=false) private long bytes;
    @Column(name="creado_por",nullable=false) private Long creadoPor;
}
