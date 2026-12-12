package ec.edu.bellini.sagab.modules.activities.service;

import ec.edu.bellini.sagab.modules.activities.dto.request.TareaRequests;
import ec.edu.bellini.sagab.modules.activities.dto.response.TareaResponses;

import ec.edu.bellini.sagab.modules.academic.service.AsignacionDocenteService;
import ec.edu.bellini.sagab.modules.grades.service.CalificacionService;
import ec.edu.bellini.sagab.modules.notifications.entity.Notificacion;
import ec.edu.bellini.sagab.modules.notifications.service.NotificacionService;
import ec.edu.bellini.sagab.modules.storage.service.FileValidationService;
import ec.edu.bellini.sagab.modules.storage.service.StorageService;
import ec.edu.bellini.sagab.modules.students.service.EstudianteService;

import ec.edu.bellini.sagab.modules.evaluations.service.EvaluationActivityGuard;
import ec.edu.bellini.sagab.modules.academic.entity.AsignacionDocente;
import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.activities.entity.Tarea;
import ec.edu.bellini.sagab.modules.activities.entity.TareaAdjunto;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.academic.repository.AsignacionDocenteRepository;
import ec.edu.bellini.sagab.modules.activities.repository.EntregaTareaRepository;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.activities.repository.TareaAdjuntoRepository;
import ec.edu.bellini.sagab.modules.activities.repository.TareaRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.NoSuchElementException;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Deberes: el docente publica una Tarea sobre una asignación (materia+paralelo+período); se
 * genera automáticamente una entrega PENDIENTE por cada estudiante activo del paralelo. El
 * representante (o un admin) sube el archivo en nombre del estudiante — pasa a ENTREGADO — y
 * el docente la revisa — pasa a REVISADO.
 */
@Service
public class TareaService {

    private final TareaRepository tareas;
    private final EntregaTareaRepository entregas;
    private final TareaAdjuntoRepository adjuntos;
    private final AsignacionDocenteRepository asignaciones;
    private final EstudianteRepository estudiantes;
    private final UsuarioRepository usuarios;
    private final EstudianteService estudianteService;
    private final AsignacionDocenteService asignacionDocenteService;
    private final StorageService storage;
    private final FileValidationService validacion;
    private final CalificacionService calificacionService;
    private final NotificacionService notificacionService;
    private final EvaluationActivityGuard evaluaciones;
    private final long maxBytesDeber;

    public TareaService(TareaRepository tareas, EntregaTareaRepository entregas, TareaAdjuntoRepository adjuntos,
                        AsignacionDocenteRepository asignaciones, EstudianteRepository estudiantes,
                        UsuarioRepository usuarios, EstudianteService estudianteService,
                        AsignacionDocenteService asignacionDocenteService,
                        StorageService storage, FileValidationService validacion,
                        CalificacionService calificacionService, NotificacionService notificacionService,
                        EvaluationActivityGuard evaluaciones,
                        @Value("${sagab.uploads.max-mb-deberes}") long maxMbDeber) {
        this.tareas = tareas;
        this.entregas = entregas;
        this.adjuntos = adjuntos;
        this.asignaciones = asignaciones;
        this.estudiantes = estudiantes;
        this.usuarios = usuarios;
        this.estudianteService = estudianteService;
        this.asignacionDocenteService = asignacionDocenteService;
        this.storage = storage;
        this.validacion = validacion;
        this.calificacionService = calificacionService;
        this.notificacionService = notificacionService;
        this.evaluaciones = evaluaciones;
        this.maxBytesDeber = maxMbDeber * 1024 * 1024;
    }

    @Transactional
    public TareaResponses.TareaResponse crear(TareaRequests.CrearTareaRequest req, Authentication auth) {
        validarPublicacion(req.fechaLimite(), req.puntaje());
        AsignacionDocente asignacion = asignaciones.findById(req.idAsignacion())
                .orElseThrow(() -> new NoSuchElementException("La asignación no existe"));
        asignacionDocenteService.exigirDueñoDeAsignacion(asignacion, auth);

        Long idUsuario = usuarios.findByEmail(auth.getName()).orElseThrow().getId();

        Tarea t = new Tarea();
        t.setAsignacion(asignacion);
        t.setTitulo(req.titulo());
        t.setDescripcion(req.descripcion());
        t.setFechaLimite(req.fechaLimite());
        t.setParcial(req.parcial());
        t.setPuntaje(req.puntaje());
        t.setCreadoPor(idUsuario);
        t = tareas.save(t);
        // creado_en es DEFAULT now() en la BD (columna insertable=false/updatable=false en la
        // entidad): se refleja al releer, pero no en esta misma instancia tras el save(); se
        // completa aquí solo para que la respuesta de creación no muestre null.
        t.setCreadoEn(OffsetDateTime.now());

        // Una entrega PENDIENTE por cada estudiante activo del paralelo de la asignación.
        List<Estudiante> roster = estudiantes.findByParaleloIdAndActivoTrueOrderByApellidosAscNombresAsc(
                asignacion.getParalelo().getId());
        Tarea tareaFinal = t;
        List<EntregaTarea> nuevas = roster.stream().map(est -> {
            EntregaTarea e = new EntregaTarea();
            e.setTarea(tareaFinal);
            e.setEstudiante(est);
            return e;
        }).toList();
        entregas.saveAll(nuevas);

        return toTareaResponse(t);
    }

    /** Edita los datos de un deber ya publicado (título, descripción, fecha límite, parcial,
     * puntaje) — la asignación no se puede cambiar. Solo el docente dueño de la asignación. */
    @Transactional
    public TareaResponses.TareaResponse editar(Long idTarea, TareaRequests.EditarTareaRequest req, Authentication auth) {
        validarPublicacion(req.fechaLimite(), req.puntaje());
        Tarea t = tareas.findById(idTarea).orElseThrow(() -> new NoSuchElementException("La tarea no existe"));
        asignacionDocenteService.exigirDueñoDeAsignacion(t.getAsignacion(), auth);
        evaluaciones.exigirActividadTradicional(idTarea);

        if (t.getParcial() != req.parcial()) {
            boolean tieneEntregasIniciadas = entregas.findByTareaId(idTarea).stream()
                    .anyMatch(e -> e.getEstado() != EntregaTarea.EstadoEntrega.PENDIENTE);
            if (tieneEntregasIniciadas) {
                throw new IllegalArgumentException(
                        "No se puede cambiar el parcial de una tarea que ya tiene entregas");
            }
        }

        t.setTitulo(req.titulo());
        t.setDescripcion(req.descripcion());
        t.setFechaLimite(req.fechaLimite());
        t.setParcial(req.parcial());
        t.setPuntaje(req.puntaje());
        t = tareas.save(t);
        return toTareaResponse(t);
    }

    private void validarPublicacion(OffsetDateTime fechaLimite, BigDecimal puntaje) {
        if (fechaLimite == null || !fechaLimite.isAfter(OffsetDateTime.now())) {
            throw new IllegalArgumentException("La fecha límite del deber debe estar en el futuro");
        }
        if (puntaje == null || puntaje.compareTo(new BigDecimal("0.01")) < 0
                || puntaje.compareTo(new BigDecimal("999.99")) > 0) {
            throw new IllegalArgumentException("El puntaje debe estar entre 0.01 y 999.99");
        }
        try {
            puntaje.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("El puntaje admite como máximo dos decimales");
        }
    }

    /**
     * Elimina un deber que todavía no tiene ninguna entrega subida ni calificada — evita borrar
     * por accidente trabajo ya entregado por los estudiantes o notas ya registradas por el
     * docente. Borra primero las entregas PENDIENTE generadas al publicar (sin archivo, sin FK
     * cascade en BD) y el material de apoyo (con sus objetos en el bucket), y al final la tarea.
     */
    @Transactional
    public void eliminar(Long idTarea, Authentication auth) {
        Tarea t = tareas.findById(idTarea).orElseThrow(() -> new NoSuchElementException("La tarea no existe"));
        asignacionDocenteService.exigirDueñoDeAsignacion(t.getAsignacion(), auth);
        evaluaciones.exigirActividadTradicional(idTarea);

        List<EntregaTarea> entregasDeLaTarea = entregas.findByTareaId(idTarea);
        boolean hayTrabajoDeEstudiantes = entregasDeLaTarea.stream()
                .anyMatch(e -> e.getEstado() != EntregaTarea.EstadoEntrega.PENDIENTE);
        if (hayTrabajoDeEstudiantes) {
            throw new IllegalArgumentException("No se puede eliminar un deber con entregas ya subidas o calificadas.");
        }

        List<TareaAdjunto> adjuntosDeLaTarea = adjuntos.findByTareaIdOrderByCreadoEnDesc(idTarea);
        adjuntosDeLaTarea.forEach(a -> storage.eliminar(a.getArchivoUrl()));
        adjuntos.deleteAll(adjuntosDeLaTarea);

        entregas.deleteAll(entregasDeLaTarea);
        tareas.delete(t);
    }

    @Transactional(readOnly = true)
    public List<TareaResponses.TareaResponse> porAsignacion(Long idAsignacion, Authentication auth) {
        AsignacionDocente asignacion = asignaciones.findById(idAsignacion)
                .orElseThrow(() -> new NoSuchElementException("La asignación no existe"));
        asignacionDocenteService.exigirDueñoDeAsignacion(asignacion, auth);
        List<Tarea> lista = tareas.findByAsignacionIdOrderByFechaLimiteDesc(idAsignacion);
        Set<Long> idsEvaluaciones = evaluaciones.idsTareasEvaluacion(lista.stream().map(Tarea::getId).toList());
        return lista.stream().map(t -> toTareaResponse(t, idsEvaluaciones.contains(t.getId()))).toList();
    }

    /** Entregas de una tarea (todas, para que el docente las revise). */
    @Transactional(readOnly = true)
    public List<TareaResponses.EntregaResponse> entregasDeTarea(Long idTarea, Authentication auth) {
        Tarea t = tareas.findById(idTarea).orElseThrow(() -> new NoSuchElementException("La tarea no existe"));
        asignacionDocenteService.exigirDueñoDeAsignacion(t.getAsignacion(), auth);
        boolean esEvaluacion = evaluaciones.esEvaluacion(idTarea);
        return entregas.findByTareaId(idTarea).stream()
                .sorted((a, b) -> a.getEstudiante().nombreCompleto().compareToIgnoreCase(b.getEstudiante().nombreCompleto()))
                .map(e -> toEntregaResponse(e, t, esEvaluacion))
                .toList();
    }

    /** Entregas (todas las tareas) de un estudiante — Portal Familiar. */
    @Transactional(readOnly = true)
    public List<TareaResponses.EntregaResponse> misEntregas(Long idEstudiante, Authentication auth) {
        if (!estudianteService.esPropio(idEstudiante, auth)) {
            throw new AccessDeniedException("No autorizado para consultar este estudiante");
        }
        List<EntregaTarea> lista = entregas.findByEstudianteIdOrderByFechaEntregaDesc(idEstudiante);
        Map<Long, Tarea> tareasPorId = tareas.findAllById(lista.stream().map(e -> e.getTarea().getId()).distinct().toList())
                .stream().collect(Collectors.toMap(Tarea::getId, Function.identity()));
        Set<Long> idsEvaluaciones = evaluaciones.idsTareasEvaluacion(tareasPorId.keySet());
        return lista.stream()
                .map(e -> toEntregaResponse(e, tareasPorId.get(e.getTarea().getId()),
                        idsEvaluaciones.contains(e.getTarea().getId())))
                .toList();
    }

    @Transactional
    public TareaResponses.EntregaResponse subirEntrega(Long idTarea, Long idEstudiante, MultipartFile file, Authentication auth) {
        if (!estudianteService.esPropio(idEstudiante, auth)) {
            throw new AccessDeniedException("No autorizado para entregar en nombre de este estudiante");
        }
        evaluaciones.exigirActividadTradicional(idTarea);
        EntregaTarea e = entregas.findByTareaIdAndEstudianteIdForUpdate(idTarea, idEstudiante)
                .orElseThrow(() -> new NoSuchElementException("No existe una entrega pendiente para ese estudiante en esa tarea"));
        if (e.getEstado() != EntregaTarea.EstadoEntrega.PENDIENTE
                || e.getArchivoUrl() != null || e.getFechaEntrega() != null) {
            throw new IllegalArgumentException(
                    "El deber ya fue enviado y quedó cerrado; no se puede editar ni reemplazar el archivo");
        }
        if (OffsetDateTime.now().isAfter(e.getTarea().getFechaLimite())) {
            throw new IllegalArgumentException("Ya venció la fecha límite de este deber; no se puede enviar la entrega.");
        }

        FileValidationService.Resultado r = validacion.validarDeber(file, maxBytesDeber);
        String clave = storage.generarClave("deberes/" + idTarea + "/" + idEstudiante, file.getOriginalFilename());
        storage.subir(clave, r.contenido(), r.mimeType());

        e.setArchivoUrl(clave);
        e.setArchivoNombreOriginal(file.getOriginalFilename());
        e.setArchivoMimeType(r.mimeType());
        e.setArchivoTamanoBytes((long) r.contenido().length);
        e.setFechaEntrega(OffsetDateTime.now());
        e.setEstado(EntregaTarea.EstadoEntrega.ENTREGADO);
        entregas.save(e);
        Usuario docente = e.getTarea().getAsignacion().getDocente().getUsuario();
        if (docente != null) {
            notificacionService.crearGenerica(docente.getId(), ec.edu.bellini.sagab.modules.notifications.entity.Notificacion.TipoNotificacion.SISTEMA,
                    e.getEstudiante().nombreCompleto() + " envió el deber \""
                            + e.getTarea().getTitulo() + "\" de "
                            + e.getTarea().getAsignacion().getMateria().getNombre() + ".");
        }

        return toEntregaResponse(e, e.getTarea());
    }

    @Transactional
    public TareaResponses.EntregaResponse revisar(Long idEntrega, TareaRequests.RevisarEntregaRequest req, Authentication auth) {
        // Serializa revisiones concurrentes: sin el lock dos peticiones podían considerar la
        // misma entrega como no calificada, sobrescribirse y emitir notificaciones duplicadas.
        EntregaTarea e = entregas.findByIdForUpdate(idEntrega)
                .orElseThrow(() -> new NoSuchElementException("La entrega no existe"));
        asignacionDocenteService.exigirDueñoDeAsignacion(e.getTarea().getAsignacion(), auth);
        evaluaciones.exigirActividadTradicional(e.getTarea().getId());
        if (e.getEstado() == EntregaTarea.EstadoEntrega.PENDIENTE) {
            throw new IllegalArgumentException("No se puede revisar una entrega que el estudiante todavía no ha subido");
        }
        BigDecimal notaAnterior = e.getNota();
        if (notaAnterior != null && (req.nota() == null || notaAnterior.compareTo(req.nota()) != 0)) {
            throw new IllegalArgumentException(
                    "Una nota ya registrada solo puede cambiar mediante una solicitud a Secretaría");
        }
        boolean primeraCalificacion = notaAnterior == null && req.nota() != null;
        Long idUsuario = usuarios.findByEmail(auth.getName()).orElseThrow().getId();
        e.setObservacionDocente(req.observacionDocente());
        e.setNota(req.nota());
        e.setEstado(EntregaTarea.EstadoEntrega.REVISADO);
        e.setRevisadoPor(idUsuario);
        e.setFechaRevision(OffsetDateTime.now());
        entregas.save(e);
        if (req.nota() != null) {
            calificacionService.sincronizarDesdeActividades(e, idUsuario);
            if (primeraCalificacion) {
                notificacionService.notificarActividadCalificada(e.getEstudiante(),
                        e.getTarea().getAsignacion().getMateria().getNombre(), e.getTarea().getTitulo(), req.nota());
            }
        }
        return toEntregaResponse(e, e.getTarea());
    }

    /** URL de descarga temporal del archivo entregado, verificando permisos primero. */
    @Transactional(readOnly = true)
    public String urlDescarga(Long idEntrega, Authentication auth) {
        EntregaTarea e = entregas.findById(idEntrega)
                .orElseThrow(() -> new NoSuchElementException("La entrega no existe"));
        boolean esDocenteODuenio = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))
                || auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))
                || asignacionDocenteService.esDocenteDeLaAsignacion(e.getTarea().getAsignacion(), auth);
        if (!esDocenteODuenio && !estudianteService.esPropio(e.getEstudiante().getId(), auth)) {
            throw new AccessDeniedException("No autorizado para descargar este archivo");
        }
        if (e.getArchivoUrl() == null) {
            throw new NoSuchElementException("Esta entrega todavía no tiene un archivo subido");
        }
        return storage.urlDescargaTemporal(e.getArchivoUrl());
    }

    /** Material de apoyo de la tarea — el docente dueño sin restricción; el estudiante/representante
     * debe indicar idEstudiante y tener una entrega para esa tarea (ver EntregaTareaRepository). */
    @Transactional(readOnly = true)
    public List<TareaResponses.AdjuntoTareaResponse> adjuntosDeTarea(Long idTarea, Long idEstudiante, Authentication auth) {
        Tarea t = tareas.findById(idTarea).orElseThrow(() -> new NoSuchElementException("La tarea no existe"));
        boolean esDocenteODuenio = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))
                || auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))
                || asignacionDocenteService.esDocenteDeLaAsignacion(t.getAsignacion(), auth);
        if (!esDocenteODuenio) {
            if (idEstudiante == null || !estudianteService.esPropio(idEstudiante, auth)
                    || entregas.findByTareaIdAndEstudianteId(idTarea, idEstudiante).isEmpty()) {
                throw new AccessDeniedException("No autorizado para consultar el material de esta tarea");
            }
        }
        return adjuntos.findByTareaIdOrderByCreadoEnDesc(idTarea).stream().map(this::toAdjuntoResponse).toList();
    }

    /** Sube material de apoyo (guía, imagen de referencia, etc.) — exclusivo del docente dueño. */
    @Transactional
    public TareaResponses.AdjuntoTareaResponse subirAdjunto(Long idTarea, String nombre, MultipartFile file, Authentication auth) {
        Tarea t = tareas.findById(idTarea).orElseThrow(() -> new NoSuchElementException("La tarea no existe"));
        asignacionDocenteService.exigirDueñoDeAsignacion(t.getAsignacion(), auth);
        evaluaciones.exigirActividadTradicional(idTarea);

        FileValidationService.Resultado r = validacion.validarMaterialClase(file, maxBytesDeber);
        String clave = storage.generarClave("tareas/" + idTarea + "/adjuntos", file.getOriginalFilename());
        storage.subir(clave, r.contenido(), r.mimeType());

        Long idUsuario = usuarios.findByEmail(auth.getName()).orElseThrow().getId();
        TareaAdjunto a = new TareaAdjunto();
        a.setTarea(t);
        a.setNombre(nombre);
        a.setArchivoUrl(clave);
        a.setArchivoNombreOriginal(file.getOriginalFilename());
        a.setArchivoMimeType(r.mimeType());
        a.setArchivoTamanoBytes((long) r.contenido().length);
        a.setCreadoPor(idUsuario);
        a = adjuntos.save(a);
        return toAdjuntoResponse(a);
    }

    /** URL de descarga temporal de un adjunto, con la misma regla de acceso que adjuntosDeTarea(). */
    @Transactional(readOnly = true)
    public String urlDescargaAdjunto(Long idAdjunto, Long idEstudiante, Authentication auth) {
        TareaAdjunto a = adjuntos.findById(idAdjunto)
                .orElseThrow(() -> new NoSuchElementException("El adjunto no existe"));
        adjuntosDeTarea(a.getTarea().getId(), idEstudiante, auth); // reutiliza el chequeo de acceso
        return storage.urlDescargaTemporal(a.getArchivoUrl());
    }

    /** Elimina un adjunto de material de apoyo — exclusivo del docente dueño. */
    @Transactional
    public void eliminarAdjunto(Long idAdjunto, Authentication auth) {
        TareaAdjunto a = adjuntos.findById(idAdjunto)
                .orElseThrow(() -> new NoSuchElementException("El adjunto no existe"));
        asignacionDocenteService.exigirDueñoDeAsignacion(a.getTarea().getAsignacion(), auth);
        evaluaciones.exigirActividadTradicional(a.getTarea().getId());
        storage.eliminar(a.getArchivoUrl());
        adjuntos.delete(a);
    }

    private TareaResponses.AdjuntoTareaResponse toAdjuntoResponse(TareaAdjunto a) {
        return new TareaResponses.AdjuntoTareaResponse(a.getId(), a.getNombre(), a.getArchivoNombreOriginal(),
                a.getArchivoMimeType(), a.getArchivoTamanoBytes(), a.getCreadoEn());
    }

    private TareaResponses.TareaResponse toTareaResponse(Tarea t) {
        return toTareaResponse(t, evaluaciones.esEvaluacion(t.getId()));
    }

    private TareaResponses.TareaResponse toTareaResponse(Tarea t, boolean evaluacion) {
        return new TareaResponses.TareaResponse(
                t.getId(), t.getTitulo(), t.getDescripcion(), t.getFechaLimite(), t.getParcial(), t.getPuntaje(),
                t.getAsignacion().getMateria().getNombre(), t.getAsignacion().getParalelo().etiqueta(),
                t.getCreadoEn(), evaluacion);
    }

    private TareaResponses.EntregaResponse toEntregaResponse(EntregaTarea e, Tarea t) {
        return toEntregaResponse(e, t, evaluaciones.esEvaluacion(t.getId()));
    }

    private TareaResponses.EntregaResponse toEntregaResponse(EntregaTarea e, Tarea t, boolean evaluacion) {
        return new TareaResponses.EntregaResponse(
                e.getId(), t.getId(), t.getTitulo(),
                t.getAsignacion().getMateria().getNombre(), t.getAsignacion().getParalelo().etiqueta(),
                t.getFechaLimite(), t.getParcial(), t.getPuntaje(), e.getEstudiante().getId(), e.getEstudiante().nombreCompleto(),
                e.getEstado().name(), e.getArchivoNombreOriginal(), e.getFechaEntrega(),
                e.getObservacionDocente(), e.getNota(), evaluacion);
    }
}
