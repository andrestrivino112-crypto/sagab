package ec.edu.bellini.sagab.modules.virtualclassrooms.repository;

import ec.edu.bellini.sagab.modules.virtualclassrooms.entity.ClaseVirtual;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface ClaseVirtualRepository extends JpaRepository<ClaseVirtual, Long> {
    @EntityGraph(attributePaths = {"asignacion.materia", "asignacion.paralelo", "asignacion.periodo", "asignacion.docente.usuario"})
    @Query("SELECT c FROM ClaseVirtual c WHERE c.inicio < :hasta AND c.fin >= :desde ORDER BY c.inicio")
    List<ClaseVirtual> enRango(@Param("desde") OffsetDateTime desde, @Param("hasta") OffsetDateTime hasta);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ClaseVirtual c WHERE c.id = :id")
    Optional<ClaseVirtual> bloquear(@Param("id") Long id);

    @EntityGraph(attributePaths = {"asignacion.materia", "asignacion.paralelo", "asignacion.periodo", "asignacion.docente.usuario"})
    @Override Optional<ClaseVirtual> findById(Long id);
}
