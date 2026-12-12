package ec.edu.bellini.sagab.modules.evaluations.entity;

import com.fasterxml.jackson.databind.JsonNode;
import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity @Table(name="evaluacion_intento") @Getter @Setter
public class EvaluationAttempt {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="id_intento") private Long id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="id_evaluacion") private Evaluation evaluacion;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="id_entrega") private EntregaTarea entrega;
    @Column(nullable=false) private int numero;
    @Column(nullable=false) private UUID solicitud;
    @Column(nullable=false,length=30) private String estado="EN_CURSO";
    @Column(name="iniciado_en",nullable=false) private OffsetDateTime iniciadoEn;
    @Column(name="vence_en",nullable=false) private OffsetDateTime venceEn;
    @Column(name="entregado_en") private OffsetDateTime entregadoEn;
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable=false,columnDefinition="jsonb") private JsonNode respuestas;
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable=false,columnDefinition="jsonb") private JsonNode puntos;
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable=false,columnDefinition="jsonb") private JsonNode pendientes;
    @Column(name="revisado_por") private Long revisadoPor;
    @Column(name="revisado_en") private OffsetDateTime revisadoEn;
    @Column(length=500) private String observacion;
    @Version @Column(nullable=false) private long revision;
}
