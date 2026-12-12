package ec.edu.bellini.sagab.modules.virtualclassrooms.entity;

import ec.edu.bellini.sagab.modules.academic.entity.AsignacionDocente;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.OffsetDateTime;

@Entity
@Table(name = "clase_virtual", schema = "sagab")
@Getter @Setter
public class ClaseVirtual {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_clase") private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_asignacion") private AsignacionDocente asignacion;
    @Column(nullable = false, length = 150) private String titulo;
    @Column(length = 2000) private String descripcion;
    @Column(nullable = false) private OffsetDateTime inicio;
    @Column(nullable = false) private OffsetDateTime fin;
    @Column(nullable = false, unique = true, length = 80) private String sala;
    @Column(nullable = false, length = 20) private String estado = "PROGRAMADA";
    @Column(name = "actividad_posterior", length = 2000) private String actividadPosterior;
    @Version @Column(nullable = false) private long version;
    @Column(name = "creado_por", nullable = false) private Long creadoPor;
    @Column(name = "creado_en", insertable = false, updatable = false) private OffsetDateTime creadoEn;
}
