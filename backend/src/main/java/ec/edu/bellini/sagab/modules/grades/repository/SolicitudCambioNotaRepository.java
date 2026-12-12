package ec.edu.bellini.sagab.modules.grades.repository;

import ec.edu.bellini.sagab.modules.grades.entity.SolicitudCambioNota;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SolicitudCambioNotaRepository extends JpaRepository<SolicitudCambioNota, Long> {
    boolean existsByEntregaIdAndEstado(Long idEntrega, SolicitudCambioNota.EstadoSolicitud estado);

    @Query("SELECT s.entrega.id FROM SolicitudCambioNota s WHERE s.estado = :estado AND s.entrega.id IN :idsEntrega")
    List<Long> findEntregaIdsByEstadoAndEntregaIdIn(@Param("estado") SolicitudCambioNota.EstadoSolicitud estado,
                                                     @Param("idsEntrega") List<Long> idsEntrega);

    @EntityGraph(attributePaths = {
            "entrega.estudiante", "entrega.tarea.asignacion.materia", "entrega.tarea.asignacion.paralelo",
            "solicitadoPor", "resueltoPor"
    })
    List<SolicitudCambioNota> findBySolicitadoPorIdOrderBySolicitadoEnDesc(Long idUsuario);

    @EntityGraph(attributePaths = {
            "entrega.estudiante", "entrega.tarea.asignacion.materia", "entrega.tarea.asignacion.paralelo",
            "solicitadoPor", "resueltoPor"
    })
    List<SolicitudCambioNota> findByEstadoOrderBySolicitadoEnAsc(SolicitudCambioNota.EstadoSolicitud estado);

    @EntityGraph(attributePaths = {
            "entrega.estudiante", "entrega.tarea.asignacion.materia", "entrega.tarea.asignacion.paralelo",
            "solicitadoPor", "resueltoPor"
    })
    List<SolicitudCambioNota> findTop200ByOrderBySolicitadoEnDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SolicitudCambioNota s WHERE s.id = :id")
    Optional<SolicitudCambioNota> findByIdForUpdate(@Param("id") Long id);
}
