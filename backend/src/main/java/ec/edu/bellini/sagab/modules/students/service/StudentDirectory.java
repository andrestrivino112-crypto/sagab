package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.students.repository.RepresentanteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/** Consultas académicas públicas acotadas a una cuenta conocida por el módulo de identidad. */
@Service
@Transactional(readOnly = true)
public class StudentDirectory {
    private final EstudianteRepository estudiantes;
    private final RepresentanteRepository representantes;
    public StudentDirectory(EstudianteRepository estudiantes, RepresentanteRepository representantes) {
        this.estudiantes = estudiantes; this.representantes = representantes;
    }
    public List<Estudiante> porCuentaEstudiante(Long idUsuario) {
        return estudiantes.findByUsuarioId(idUsuario).filter(Estudiante::isActivo).map(List::of).orElse(List.of());
    }
    public List<Estudiante> porCuentaRepresentante(Long idUsuario) {
        return representantes.findByUsuarioId(idUsuario)
                .map(r -> estudiantes.findByRepresentanteIdAndActivoTrue(r.getId())).orElse(List.of());
    }
}
