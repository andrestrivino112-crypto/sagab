package ec.edu.bellini.sagab.modules.academic.service;

import ec.edu.bellini.sagab.modules.academic.entity.AsignacionDocente;
import ec.edu.bellini.sagab.modules.academic.entity.Paralelo;
import ec.edu.bellini.sagab.modules.academic.repository.AsignacionDocenteRepository;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.identity.service.IdentityDirectory;
import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.students.service.StudentDirectory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class AcademicAccessService implements AcademicAccess {
    private final AsignacionDocenteRepository asignaciones;
    private final AsignacionDocenteService permisos;
    private final IdentityDirectory identidades;
    private final StudentDirectory estudiantes;
    public AcademicAccessService(AsignacionDocenteRepository asignaciones, AsignacionDocenteService permisos,
            IdentityDirectory identidades, StudentDirectory estudiantes) {
        this.asignaciones = asignaciones; this.permisos = permisos;
        this.identidades = identidades; this.estudiantes = estudiantes;
    }
    @Override public Usuario usuario(Authentication auth) { return identidades.actual(auth); }
    @Override public AsignacionDocente asignacionGestionable(Long id, Authentication auth) {
        AsignacionDocente a = asignaciones.findById(id).orElseThrow(() -> new NoSuchElementException("La asignación no existe"));
        exigirGestor(a, auth);
        if (!a.getPeriodo().isActivo()) throw new IllegalArgumentException("El período académico no está activo");
        return a;
    }
    @Override public void exigirGestor(AsignacionDocente asignacion, Authentication auth) {
        if (!tieneRol(auth, "DOCENTE", "ADMIN", "SUPER_ADMIN")) throw new AccessDeniedException("Acceso denegado");
        permisos.exigirDueñoDeAsignacion(asignacion, auth);
    }
    @Override public Scope alcance(Authentication auth, Long idEstudiante) {
        Usuario usuario = usuario(auth);
        boolean admin = tieneRol(auth, "ADMIN", "SUPER_ADMIN");
        if (admin || tieneRol(auth, "DOCENTE")) return new Scope(admin, auth.getName(), Set.of(), tieneRol(auth, "DOCENTE"));
        List<Estudiante> propios;
        if (tieneRol(auth, "ESTUDIANTE")) propios = estudiantes.porCuentaEstudiante(usuario.getId());
        else if (tieneRol(auth, "REPRESENTANTE")) propios = estudiantes.porCuentaRepresentante(usuario.getId());
        else throw new AccessDeniedException("Acceso denegado");
        if (idEstudiante != null && propios.stream().noneMatch(e -> idEstudiante.equals(e.getId()))) throw new AccessDeniedException("Acceso denegado");
        Set<Integer> paralelos = propios.stream().filter(Estudiante::isActivo)
                .filter(e -> idEstudiante == null || idEstudiante.equals(e.getId()))
                .map(Estudiante::getParalelo).filter(Objects::nonNull).map(Paralelo::getId).collect(Collectors.toSet());
        return new Scope(false, auth.getName(), Set.copyOf(paralelos), false);
    }
    private boolean tieneRol(Authentication auth, String... roles) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> Arrays.stream(roles).anyMatch(r -> a.getAuthority().equals("ROLE_" + r)));
    }
}
