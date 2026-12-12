package ec.edu.bellini.sagab.modules.evaluations.integration;

import ec.edu.bellini.sagab.modules.academic.entity.AsignacionDocente;
import ec.edu.bellini.sagab.modules.academic.repository.AsignacionDocenteRepository;
import ec.edu.bellini.sagab.modules.academic.service.AsignacionDocenteService;
import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import ec.edu.bellini.sagab.modules.activities.entity.Tarea;
import ec.edu.bellini.sagab.modules.activities.repository.EntregaTareaRepository;
import ec.edu.bellini.sagab.modules.activities.repository.EntregaTareaStateRepository;
import ec.edu.bellini.sagab.modules.activities.repository.TareaRepository;
import ec.edu.bellini.sagab.modules.grades.service.CalificacionService;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import ec.edu.bellini.sagab.modules.notifications.entity.Notificacion;
import ec.edu.bellini.sagab.modules.notifications.service.NotificacionService;
import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.students.service.EstudianteService;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;

/** Único adaptador de evaluaciones al núcleo académico existente. Nunca crea un segundo libro. */
@Component
public class EvaluationAcademicBridge {
    private final AsignacionDocenteRepository asignaciones;
    private final EstudianteRepository estudiantes;
    private final UsuarioRepository usuarios;
    private final TareaRepository tareas;
    private final EntregaTareaRepository entregas;
    private final EntregaTareaStateRepository estadosEntrega;
    private final AsignacionDocenteService permisos;
    private final EstudianteService familias;
    private final CalificacionService calificaciones;
    private final NotificacionService notificaciones;
    public EvaluationAcademicBridge(AsignacionDocenteRepository asignaciones, EstudianteRepository estudiantes,
            UsuarioRepository usuarios,TareaRepository tareas,EntregaTareaRepository entregas,
            EntregaTareaStateRepository estadosEntrega,
            AsignacionDocenteService permisos,EstudianteService familias,CalificacionService calificaciones,
            NotificacionService notificaciones) {
        this.asignaciones=asignaciones; this.estudiantes=estudiantes; this.usuarios=usuarios;
        this.tareas=tareas; this.entregas=entregas; this.permisos=permisos; this.familias=familias;
        this.estadosEntrega=estadosEntrega;
        this.calificaciones=calificaciones; this.notificaciones=notificaciones;
    }
    public AsignacionDocente asignacion(Long id,Authentication auth) {
        AsignacionDocente a=asignaciones.findById(id).orElseThrow(()->new NoSuchElementException("La asignación no existe"));
        permisos.exigirDueñoDeAsignacion(a,auth); return a;
    }
    public void exigirGestion(AsignacionDocente a,Authentication auth) {
        if (!esSuperAdmin(auth) && !tieneRol(auth,"DOCENTE")) throw new AccessDeniedException("No autorizado");
        permisos.exigirDueñoDeAsignacion(a,auth);
    }
    public boolean esSuperAdmin(Authentication auth) { return tieneRol(auth,"SUPER_ADMIN"); }
    public boolean tieneRol(Authentication auth,String rol) {
        return auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_"+rol));
    }
    public Long actor(Authentication auth) { return usuarios.findByEmail(auth.getName()).orElseThrow().getId(); }
    public Estudiante alumno(Authentication auth) {
        if(!tieneRol(auth,"ESTUDIANTE")) throw new AccessDeniedException("Solo el estudiante puede responder");
        return estudiantes.findByUsuarioId(actor(auth)).filter(Estudiante::isActivo)
                .orElseThrow(()->new AccessDeniedException("No tiene una matrícula activa"));
    }
    public Estudiante familiar(Long id,Authentication auth) {
        if (!familias.esPropio(id,auth)) throw new AccessDeniedException("No autorizado");
        return estudiantes.findById(id).filter(Estudiante::isActivo)
                .orElseThrow(()->new NoSuchElementException("El estudiante no está disponible"));
    }
    public Tarea crearActividad(AsignacionDocente a,String titulo,String descripcion,OffsetDateTime cierre,
            short parcial,BigDecimal puntos,Long actor) {
        Tarea t=new Tarea();t.setAsignacion(a);t.setTitulo(titulo);t.setDescripcion(descripcion);
        t.setFechaLimite(cierre);t.setParcial(parcial);t.setPuntaje(puntos);t.setCreadoPor(actor);
        t=tareas.saveAndFlush(t);
        Tarea tarea=t;
        entregas.saveAll(estudiantes.findByParaleloIdAndActivoTrueOrderByApellidosAscNombresAsc(a.getParalelo().getId())
            .stream().map(est->{EntregaTarea e=new EntregaTarea();e.setTarea(tarea);e.setEstudiante(est);return e;}).toList());
        entregas.flush(); return t;
    }
    public List<EntregaTarea> entregas(Long idTarea) { return entregas.findByTareaId(idTarea); }
    public EntregaTarea entrega(Long idTarea,Long idEstudiante) {
        return entregas.findByTareaIdAndEstudianteIdForUpdate(idTarea,idEstudiante)
                .orElseThrow(()->new AccessDeniedException("La evaluación no está asignada al estudiante"));
    }
    public EntregaTarea bloquearEntrega(Long id) {
        return estadosEntrega.bloquearActualizada(id);
    }
    public void marcarEntregada(EntregaTarea e,OffsetDateTime cuando) {
        if(e.getEstado()==EntregaTarea.EstadoEntrega.PENDIENTE) {
            e.setEstado(EntregaTarea.EstadoEntrega.ENTREGADO);e.setFechaEntrega(cuando);entregas.saveAndFlush(e);
        }
    }
    public void consolidar(EntregaTarea e,BigDecimal nota,Long actor) {
        if(e.getNota()!=null) return;
        e.setEstado(EntregaTarea.EstadoEntrega.REVISADO);e.setNota(nota);e.setRevisadoPor(actor);
        e.setFechaRevision(OffsetDateTime.now());e.setObservacionDocente("Resultado definitivo de evaluación interactiva");
        entregas.saveAndFlush(e);
        calificaciones.sincronizarDesdeActividades(e,actor);
        notificaciones.notificarActividadCalificada(e.getEstudiante(),e.getTarea().getAsignacion().getMateria().getNombre(),
                e.getTarea().getTitulo(),nota);
    }
    public void notificarDocente(AsignacionDocente a,String mensaje) {
        if(a.getDocente().getUsuario()!=null) notificaciones.crearGenerica(a.getDocente().getUsuario().getId(),
                Notificacion.TipoNotificacion.SISTEMA,mensaje);
    }
    public void notificarAlumno(Estudiante e,String mensaje) {
        if(e.getUsuario()!=null) notificaciones.crearGenerica(e.getUsuario().getId(),Notificacion.TipoNotificacion.SISTEMA,mensaje);
    }
}
