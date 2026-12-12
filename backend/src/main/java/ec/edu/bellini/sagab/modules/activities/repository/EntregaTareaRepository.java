package ec.edu.bellini.sagab.modules.activities.repository;

import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.math.BigDecimal;

public interface EntregaTareaRepository extends JpaRepository<EntregaTarea, Long> {
    List<EntregaTarea> findByTareaId(Long idTarea);
    List<EntregaTarea> findByEstudianteIdOrderByFechaEntregaDesc(Long idEstudiante);
    Optional<EntregaTarea> findByTareaIdAndEstudianteId(Long idTarea, Long idEstudiante);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM EntregaTarea e WHERE e.tarea.id = :idTarea AND e.estudiante.id = :idEstudiante")
    Optional<EntregaTarea> findByTareaIdAndEstudianteIdForUpdate(
            @Param("idTarea") Long idTarea, @Param("idEstudiante") Long idEstudiante);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM EntregaTarea e WHERE e.id = :id")
    Optional<EntregaTarea> findByIdForUpdate(@Param("id") Long id);
    List<EntregaTarea> findByTareaIdIn(List<Long> idsTarea);

    @Query(value = """
            SELECT ROUND(AVG(e.nota), 2)
            FROM sagab.entrega_tarea e
            JOIN sagab.tarea t ON t.id_tarea = e.id_tarea
            WHERE e.id_estudiante = :idEstudiante
              AND t.id_asignacion = :idAsignacion
              AND t.parcial = :parcial
              AND e.estado = 'REVISADO'
              AND e.nota IS NOT NULL
            """, nativeQuery = true)
    BigDecimal promedioRevisado(@Param("idEstudiante") Long idEstudiante,
                                @Param("idAsignacion") Long idAsignacion,
                                @Param("parcial") short parcial);

    /**
     * Genera las entregas pendientes de tareas todavía abiertas para un estudiante recién
     * matriculado. ON CONFLICT vuelve la operación idempotente ante reintentos o concurrencia.
     */
    @Modifying
    @Query(value = """
            INSERT INTO sagab.entrega_tarea (id_tarea, id_estudiante)
            SELECT t.id_tarea, :idEstudiante
              FROM sagab.tarea t
              JOIN sagab.asignacion_docente a ON a.id_asignacion = t.id_asignacion
             WHERE a.id_paralelo = :idParalelo
               AND t.fecha_limite > :ahora
            ON CONFLICT (id_tarea, id_estudiante) DO NOTHING
            """, nativeQuery = true)
    int crearPendientesParaTareasAbiertas(@Param("idEstudiante") Long idEstudiante,
                                          @Param("idParalelo") Integer idParalelo,
                                          @Param("ahora") OffsetDateTime ahora);
}
