package ec.edu.bellini.sagab.modules.evaluations.entity;

import com.fasterxml.jackson.databind.JsonNode;
import ec.edu.bellini.sagab.modules.academic.entity.AsignacionDocente;
import ec.edu.bellini.sagab.modules.activities.entity.Tarea;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.OffsetDateTime;

@Entity @Table(name="evaluacion") @Getter @Setter
public class Evaluation {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="id_evaluacion") private Long id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="id_asignacion") private AsignacionDocente asignacion;
    @OneToOne(fetch=FetchType.LAZY) @JoinColumn(name="id_tarea",unique=true) private Tarea tarea;
    @Column(nullable=false,length=150) private String titulo;
    @Column(length=1000) private String descripcion;
    @Column(length=4000) private String instrucciones;
    @Column(nullable=false) private short parcial;
    @Column(nullable=false) private OffsetDateTime apertura;
    @Column(nullable=false) private OffsetDateTime cierre;
    @Column(name="duracion_minutos",nullable=false) private int duracionMinutos;
    @Column(name="intentos_maximos",nullable=false) private int intentosMaximos;
    @Column(name="mezclar_preguntas",nullable=false) private boolean mezclarPreguntas;
    @Column(name="mezclar_opciones",nullable=false) private boolean mezclarOpciones;
    @Column(name="mostrar_correctas",nullable=false) private boolean mostrarCorrectas;
    @Column(name="publicacion_resultados",nullable=false,length=20) private String publicacionResultados;
    @Column(name="resultados_publicados",nullable=false) private boolean resultadosPublicados;
    @Column(nullable=false,length=20) private String estado="BORRADOR";
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable=false,columnDefinition="jsonb") private JsonNode preguntas;
    @Column(name="creado_por",nullable=false) private Long creadoPor;
    @Column(name="creado_en",nullable=false) private OffsetDateTime creadoEn;
    @Version @Column(nullable=false) private long revision;
}
