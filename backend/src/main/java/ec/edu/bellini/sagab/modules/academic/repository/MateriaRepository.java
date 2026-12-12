package ec.edu.bellini.sagab.modules.academic.repository;

import ec.edu.bellini.sagab.modules.academic.entity.Materia;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MateriaRepository extends JpaRepository<Materia, Integer> {
    List<Materia> findAllByOrderByNombreAsc();
}
