package ec.edu.bellini.sagab.modules.grades.entity;

import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.PostgreSQLEnumJdbcType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "solicitud_cambio_nota")
@Getter @Setter
public class SolicitudCambioNota {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_solicitud")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_entrega")
    private EntregaTarea entrega;

    @Column(name = "nota_actual", nullable = false, precision = 4, scale = 2)
    private BigDecimal notaActual;

    @Column(name = "nota_solicitada", nullable = false, precision = 4, scale = 2)
    private BigDecimal notaSolicitada;

    @Column(nullable = false, length = 500)
    private String motivo;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false, columnDefinition = "estado_solicitud_nota")
    private EstadoSolicitud estado = EstadoSolicitud.PENDIENTE;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "solicitado_por")
    private Usuario solicitadoPor;

    @Column(name = "solicitado_en", insertable = false, updatable = false)
    private OffsetDateTime solicitadoEn;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resuelto_por")
    private Usuario resueltoPor;

    @Column(name = "resuelto_en")
    private OffsetDateTime resueltoEn;

    @Column(length = 500)
    private String respuesta;

    public enum EstadoSolicitud { PENDIENTE, APROBADA, RECHAZADA }
}
