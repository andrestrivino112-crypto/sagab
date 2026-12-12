package ec.edu.bellini.sagab.modules.academic.service;

import ec.edu.bellini.sagab.modules.academic.entity.AsignacionDocente;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import org.springframework.security.core.Authentication;
import java.util.Set;

/** Frontera pública: alcance por curso y autoridad sobre una asignación. */
public interface AcademicAccess {
    record Scope(boolean admin, String email, Set<Integer> paralelos, boolean docente) {}
    Usuario usuario(Authentication auth);
    AsignacionDocente asignacionGestionable(Long id, Authentication auth);
    void exigirGestor(AsignacionDocente asignacion, Authentication auth);
    Scope alcance(Authentication auth, Long idEstudiante);
}
