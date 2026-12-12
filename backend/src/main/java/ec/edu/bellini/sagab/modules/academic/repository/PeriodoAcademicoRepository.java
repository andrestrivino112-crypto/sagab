package ec.edu.bellini.sagab.modules.academic.repository;

import ec.edu.bellini.sagab.modules.academic.entity.PeriodoAcademico;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PeriodoAcademicoRepository extends JpaRepository<PeriodoAcademico, Integer> {
    Optional<PeriodoAcademico> findFirstByActivoTrueOrderByFechaInicioDesc();
    List<PeriodoAcademico> findAllByOrderByFechaInicioDesc();
}
