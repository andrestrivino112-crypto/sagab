package ec.edu.bellini.sagab.modules.payments.repository;

import ec.edu.bellini.sagab.modules.payments.entity.Rubro;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RubroRepository extends JpaRepository<Rubro, Integer> {
    List<Rubro> findByAnioLectivoOrderByNombreAsc(String anioLectivo);
}
