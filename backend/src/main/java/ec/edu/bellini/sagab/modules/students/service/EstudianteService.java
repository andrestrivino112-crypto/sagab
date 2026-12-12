package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.response.EstudianteResponses;

import ec.edu.bellini.sagab.modules.academic.service.AsignacionDocenteService;

import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.students.entity.Representante;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.academic.repository.PeriodoAcademicoRepository;
import ec.edu.bellini.sagab.modules.students.repository.RepresentanteRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import ec.edu.bellini.sagab.modules.students.mapper.MatriculaMapper;

@Service
public class EstudianteService {

    private final EstudianteRepository estudiantes;
    private final RepresentanteRepository representantes;
    private final UsuarioRepository usuarios;
    private final AsignacionDocenteService asignacionDocenteService;
    private final PeriodoAcademicoRepository periodos;

    public EstudianteService(EstudianteRepository estudiantes, RepresentanteRepository representantes,
                             UsuarioRepository usuarios, AsignacionDocenteService asignacionDocenteService,
                             PeriodoAcademicoRepository periodos) {
        this.estudiantes = estudiantes;
        this.representantes = representantes;
        this.usuarios = usuarios;
        this.asignacionDocenteService = asignacionDocenteService;
        this.periodos = periodos;
    }

    /** Nómina de un paralelo — usada por Notas y Asistencia. DOCENTE solo la del paralelo donde dicta. */
    @Transactional(readOnly = true)
    public List<EstudianteResponses.EstudianteResumen> porParalelo(Integer idParalelo, Authentication auth) {
        asignacionDocenteService.exigirDocenteDelParalelo(idParalelo, auth);
        return estudiantes.findByParaleloIdAndActivoTrueOrderByApellidosAscNombresAsc(idParalelo).stream()
                .map(e -> new EstudianteResponses.EstudianteResumen(e.getId(), e.getCodigo(), e.nombreCompleto()))
                .toList();
    }

    /**
     * Estudiantes a los que el usuario autenticado tiene acceso propio — Portal Familiar.
     * Un REPRESENTANTE ve a todos sus representados; un ESTUDIANTE se ve solo a sí mismo
     * (cuenta 1:1 creada automáticamente en la matrícula, ver 09_estudiante_usuario.sql).
     */
    @Transactional(readOnly = true)
    public List<EstudianteResponses.EstudianteConParalelo> mios(Authentication auth) {
        List<Estudiante> propios;
        if (auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ESTUDIANTE"))) {
            propios = estudianteDe(auth).map(List::of).orElse(List.of());
        } else {
            Representante rep = representanteDe(auth);
            propios = estudiantes.findByRepresentanteIdAndActivoTrue(rep.getId());
        }
        return propios.stream()
                .map(e -> new EstudianteResponses.EstudianteConParalelo(e.getId(), e.getCodigo(), e.nombreCompleto(),
                        e.getParalelo() != null ? e.getParalelo().etiqueta() : null))
                .toList();
    }

    /** Búsqueda instantánea por nombre — selector de estudiante en Financiero (solo ADMIN). */
    @Transactional(readOnly = true)
    public List<EstudianteResponses.EstudianteConParalelo> buscar(String q) {
        return estudiantes.buscarPorNombre(q, PageRequest.of(0, 20)).stream()
                .map(e -> new EstudianteResponses.EstudianteConParalelo(e.getId(), e.getCodigo(), e.nombreCompleto(),
                        e.getParalelo() != null ? e.getParalelo().etiqueta() : null))
                .toList();
    }

    /** Nómina completa del año lectivo activo para Secretaría. */
    @Transactional(readOnly = true)
    public List<EstudianteResponses.EstudianteMatriculado> matriculadosPeriodoActivo() {
        return periodos.findFirstByActivoTrueOrderByFechaInicioDesc()
                .map(periodo -> estudiantes.matriculadosDelAnio(periodo.getAnioLectivo()).stream()
                        .map(MatriculaMapper::ficha)
                        .toList())
                .orElseGet(List::of);
    }

    /**
     * Verifica si el estudiante dado pertenece al usuario autenticado: es su representante,
     * es el propio estudiante, o (para DOCENTE) pertenece a un paralelo en el que realmente
     * dicta. ADMIN no tiene restricción. Punto único de este chequeo — lo usan
     * Calificaciones, Asistencia, Finanzas y Tareas al exponer datos de "mi hijo"/"mis datos".
     */
    @Transactional(readOnly = true)
    public boolean esPropio(Long idEstudiante, Authentication auth) {
        if (auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))
                || auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))) {
            return true;
        }
        if (auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_DOCENTE"))) {
            return estudiantes.findById(idEstudiante)
                    .map(Estudiante::getParalelo)
                    .filter(java.util.Objects::nonNull)
                    .map(paralelo -> asignacionDocenteService
                            .esDocenteDelParalelo(paralelo.getId(), auth.getName()))
                    .orElse(false);
        }
        if (auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ESTUDIANTE"))) {
            return estudianteDe(auth).map(Estudiante::getId).map(idEstudiante::equals).orElse(false);
        }
        Representante rep = representanteDe(auth);
        return estudiantes.findByRepresentanteIdAndActivoTrue(rep.getId()).stream()
                .anyMatch(e -> e.getId().equals(idEstudiante));
    }

    private Representante representanteDe(Authentication auth) {
        Long idUsuario = usuarios.findByEmail(auth.getName()).orElseThrow().getId();
        return representantes.findByUsuarioId(idUsuario)
                .orElseThrow(() -> new IllegalStateException("La cuenta no tiene un representante asociado"));
    }

    private Optional<Estudiante> estudianteDe(Authentication auth) {
        Long idUsuario = usuarios.findByEmail(auth.getName()).orElseThrow().getId();
        return estudiantes.findByUsuarioId(idUsuario);
    }
}
