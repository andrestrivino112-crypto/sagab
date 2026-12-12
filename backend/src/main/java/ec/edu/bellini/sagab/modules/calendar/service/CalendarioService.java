package ec.edu.bellini.sagab.modules.calendar.service;

import ec.edu.bellini.sagab.modules.calendar.dto.request.CalendarioRequests;
import ec.edu.bellini.sagab.modules.calendar.dto.response.CalendarioResponses;

import ec.edu.bellini.sagab.modules.academic.entity.Paralelo;
import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import ec.edu.bellini.sagab.modules.activities.entity.Tarea;
import ec.edu.bellini.sagab.modules.activities.entity.TareaAdjunto;
import ec.edu.bellini.sagab.modules.activities.repository.TareaAdjuntoRepository;
import ec.edu.bellini.sagab.modules.activities.repository.TareaRepository;
import ec.edu.bellini.sagab.modules.calendar.entity.EventoCalendario;
import ec.edu.bellini.sagab.modules.calendar.entity.EventoCalendarioAdjunto;
import ec.edu.bellini.sagab.modules.calendar.repository.EventoCalendarioAdjuntoRepository;
import ec.edu.bellini.sagab.modules.calendar.repository.EventoCalendarioRepository;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import ec.edu.bellini.sagab.modules.notifications.entity.Notificacion;
import ec.edu.bellini.sagab.modules.notifications.service.NotificacionService;
import ec.edu.bellini.sagab.modules.resources.entity.RecursoAcademico;
import ec.edu.bellini.sagab.modules.resources.repository.RecursoAcademicoRepository;
import ec.edu.bellini.sagab.modules.storage.service.FileValidationService;
import ec.edu.bellini.sagab.modules.storage.service.StorageService;
import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.students.repository.RepresentanteRepository;
import ec.edu.bellini.sagab.modules.teachers.entity.Docente;

import ec.edu.bellini.sagab.modules.virtualclassrooms.service.AulasVirtualesAgenda;
import ec.edu.bellini.sagab.modules.evaluations.service.EvaluationActivityGuard;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class CalendarioService {
    private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");
    private static final int MAX_DIAS_CONSULTA = 370;
    private static final DateTimeFormatter FECHA_NOTIFICACION = DateTimeFormatter.ofPattern(
            "EEEE d 'de' MMMM 'a las' HH:mm", Locale.forLanguageTag("es-EC"));
    private static final List<String> ROLES_NOTIFICADOS = List.of("DOCENTE", "ESTUDIANTE");

    private final EventoCalendarioRepository eventos;
    private final EventoCalendarioAdjuntoRepository adjuntosEvento;
    private final TareaRepository tareas;
    private final TareaAdjuntoRepository adjuntosTarea;
    private final RecursoAcademicoRepository recursos;
    private final UsuarioRepository usuarios;
    private final EstudianteRepository estudiantes;
    private final RepresentanteRepository representantes;
    private final FechasEcuadorService fechasEcuador;
    private final StorageService storage;
    private final FileValidationService validacionArchivos;
    private final NotificacionService notificaciones;
    private final AulasVirtualesAgenda aulas;
    private final EvaluationActivityGuard evaluaciones;
    private final long maxBytesAdjunto;

    public CalendarioService(EventoCalendarioRepository eventos, EventoCalendarioAdjuntoRepository adjuntosEvento,
                             TareaRepository tareas,
                             TareaAdjuntoRepository adjuntosTarea, RecursoAcademicoRepository recursos,
                             UsuarioRepository usuarios, EstudianteRepository estudiantes,
                             RepresentanteRepository representantes, FechasEcuadorService fechasEcuador,
                             StorageService storage, FileValidationService validacionArchivos,
                             NotificacionService notificaciones, AulasVirtualesAgenda aulas, EvaluationActivityGuard evaluaciones,
                             @Value("${sagab.uploads.max-mb-deberes}") long maxMbAdjunto) {
        this.eventos = eventos;
        this.adjuntosEvento = adjuntosEvento;
        this.tareas = tareas;
        this.adjuntosTarea = adjuntosTarea;
        this.recursos = recursos;
        this.usuarios = usuarios;
        this.estudiantes = estudiantes;
        this.representantes = representantes;
        this.fechasEcuador = fechasEcuador;
        this.storage = storage;
        this.validacionArchivos = validacionArchivos;
        this.notificaciones = notificaciones;
        this.aulas = aulas;
        this.evaluaciones = evaluaciones;
        this.maxBytesAdjunto = maxMbAdjunto * 1024 * 1024;
    }

    /** Agenda unificada: eventos institucionales, calendario oficial y vencimientos académicos. */
    @Transactional(readOnly = true)
    public List<CalendarioResponses.CalendarioItemResponse> listar(LocalDate desde, LocalDate hasta, Authentication auth) {
        validarRango(desde, hasta);
        OffsetDateTime inicio = desde.atStartOfDay(ZONA).toOffsetDateTime();
        OffsetDateTime fin = hasta.plusDays(1).atStartOfDay(ZONA).minusNanos(1).toOffsetDateTime();
        boolean admin = tieneRolAdministrativo(auth);

        List<CalendarioResponses.CalendarioItemResponse> resultado = new ArrayList<>();
        List<EventoCalendario> eventosVisibles = admin ? eventos.enRangoAdmin(inicio, fin)
                : eventos.visiblesEnRango(inicio, fin, OffsetDateTime.now(ZONA),
                    List.of(EventoCalendario.Estado.PUBLICADO, EventoCalendario.Estado.CANCELADO),
                    EventoCalendario.Estado.PROGRAMADO);
        Map<Long, List<EventoCalendarioAdjunto>> archivosPorEvento = eventosVisibles.isEmpty() ? Map.of()
                : adjuntosEvento.findByEventoIdInOrderByCreadoEnDesc(
                        eventosVisibles.stream().map(EventoCalendario::getId).toList()).stream()
                    .collect(Collectors.groupingBy(a -> a.getEvento().getId()));
        eventosVisibles.stream()
                .map(e -> eventoResponse(e, archivosPorEvento.getOrDefault(e.getId(), List.of())))
                .forEach(resultado::add);

        fechasEcuador.entre(desde, hasta).stream().map(this::fechaSistemaResponse).forEach(resultado::add);

        List<Tarea> tareasVisibles = tareasVisibles(inicio, fin, auth);
        Map<Long, List<TareaAdjunto>> archivosPorTarea = tareasVisibles.isEmpty() ? Map.of()
                : adjuntosTarea.findByTareaIdIn(tareasVisibles.stream().map(Tarea::getId).toList()).stream()
                        .collect(Collectors.groupingBy(a -> a.getTarea().getId()));
        Set<Long> idsEvaluaciones = evaluaciones.idsTareasEvaluacion(tareasVisibles.stream().map(Tarea::getId).toList());
        tareasVisibles.stream().map(t -> tareaResponse(t, archivosPorTarea.getOrDefault(t.getId(), List.of()), idsEvaluaciones.contains(t.getId())))
                .forEach(resultado::add);

        recursosVisibles(inicio, fin, auth).stream().map(this::recursoResponse).forEach(resultado::add);
        resultado.addAll(aulas.listar(desde, hasta, auth));
        resultado.sort(Comparator.comparing(CalendarioResponses.CalendarioItemResponse::inicio)
                .thenComparing(CalendarioResponses.CalendarioItemResponse::titulo));
        return resultado;
    }

    @Transactional
    public CalendarioResponses.CalendarioItemResponse crear(CalendarioRequests.GuardarEventoRequest req, Authentication auth) {
        EventoCalendario evento = new EventoCalendario();
        aplicar(evento, req);
        evento.setCreador(usuarioActual(auth));
        EventoCalendario guardado = eventos.save(evento);
        if (guardado.getEstado() == EventoCalendario.Estado.PUBLICADO) {
            notificarPublicacion(guardado);
        }
        return eventoResponse(guardado, List.of());
    }

    @Transactional
    public CalendarioResponses.CalendarioItemResponse editar(Long id, CalendarioRequests.GuardarEventoRequest req) {
        EventoCalendario evento = eventos.findById(id)
                .orElseThrow(() -> new NoSuchElementException("El evento no existe"));
        boolean publicarPorPrimeraVez = evento.getEstado() != EventoCalendario.Estado.PUBLICADO
                && req.estado() == EventoCalendario.Estado.PUBLICADO;
        aplicar(evento, req);
        EventoCalendario guardado = eventos.save(evento);
        if (publicarPorPrimeraVez) {
            notificarPublicacion(guardado);
        }
        return eventoResponse(guardado, adjuntosEvento.findByEventoIdOrderByCreadoEnDesc(guardado.getId()));
    }

    @Transactional
    public CalendarioResponses.CalendarioItemResponse duplicar(Long id, Authentication auth) {
        EventoCalendario original = eventos.findById(id)
                .orElseThrow(() -> new NoSuchElementException("El evento no existe"));
        EventoCalendario copia = new EventoCalendario();
        copia.setTitulo("Copia de " + original.getTitulo());
        copia.setDescripcion(original.getDescripcion());
        copia.setInicio(original.getInicio());
        copia.setFin(original.getFin());
        copia.setLugar(original.getLugar());
        copia.setCategoria(original.getCategoria());
        copia.setColor(original.getColor());
        copia.setEstado(EventoCalendario.Estado.BORRADOR);
        copia.setAdjuntoNombre(original.getAdjuntoNombre());
        copia.setAdjuntoUrl(original.getAdjuntoUrl());
        copia.setCreador(usuarioActual(auth));
        return eventoResponse(eventos.save(copia), List.of());
    }

    @Transactional
    public void eliminar(Long id) {
        EventoCalendario evento = eventos.findById(id)
                .orElseThrow(() -> new NoSuchElementException("El evento no existe"));
        List<EventoCalendarioAdjunto> archivos = adjuntosEvento.findByEventoIdOrderByCreadoEnDesc(id);
        archivos.forEach(a -> storage.eliminar(a.getArchivoUrl()));
        adjuntosEvento.deleteAll(archivos);
        eventos.delete(evento);
    }

    @Transactional
    public CalendarioResponses.AdjuntoResponse subirAdjunto(Long idEvento, String nombre, MultipartFile archivo,
                                                        Authentication auth) {
        EventoCalendario evento = eventos.findById(idEvento)
                .orElseThrow(() -> new NoSuchElementException("El evento no existe"));
        if (adjuntosEvento.countByEventoId(idEvento) >= 10) {
            throw new IllegalArgumentException("Un evento admite como máximo 10 archivos adjuntos");
        }
        FileValidationService.Resultado resultado = validacionArchivos.validarMaterialClase(archivo, maxBytesAdjunto);
        String original = limpio(archivo.getOriginalFilename());
        if (original == null) original = "archivo";
        if (original.length() > 255) original = original.substring(0, 255);
        String etiqueta = limpio(nombre);
        if (etiqueta == null) etiqueta = original;
        if (etiqueta.length() > 150) {
            throw new IllegalArgumentException("El nombre del adjunto supera 150 caracteres");
        }

        String clave = storage.generarClave("calendario/" + idEvento, original);
        storage.subir(clave, resultado.contenido(), resultado.mimeType());

        EventoCalendarioAdjunto adjunto = new EventoCalendarioAdjunto();
        adjunto.setEvento(evento);
        adjunto.setNombre(etiqueta);
        adjunto.setArchivoUrl(clave);
        adjunto.setArchivoNombreOriginal(original);
        adjunto.setArchivoMimeType(resultado.mimeType());
        adjunto.setArchivoTamanoBytes((long) resultado.contenido().length);
        adjunto.setCreadoPor(usuarioActual(auth).getId());
        return adjuntoResponse(adjuntosEvento.save(adjunto));
    }

    @Transactional(readOnly = true)
    public String urlDescargaAdjunto(Long idAdjunto, Authentication auth) {
        EventoCalendarioAdjunto adjunto = adjuntosEvento.findById(idAdjunto)
                .orElseThrow(() -> new NoSuchElementException("El adjunto no existe"));
        exigirEventoVisible(adjunto.getEvento(), auth);
        return storage.urlDescargaTemporal(adjunto.getArchivoUrl());
    }

    @Transactional
    public void eliminarAdjunto(Long idAdjunto) {
        EventoCalendarioAdjunto adjunto = adjuntosEvento.findById(idAdjunto)
                .orElseThrow(() -> new NoSuchElementException("El adjunto no existe"));
        storage.eliminar(adjunto.getArchivoUrl());
        adjuntosEvento.delete(adjunto);
    }

    private void aplicar(EventoCalendario evento, CalendarioRequests.GuardarEventoRequest req) {
        if (req.fin().isBefore(req.inicio())) {
            throw new IllegalArgumentException("La fecha de fin no puede ser anterior al inicio");
        }
        if (req.estado() == EventoCalendario.Estado.PROGRAMADO && req.publicarEn() == null) {
            throw new IllegalArgumentException("Un evento programado requiere fecha de publicación");
        }
        String adjuntoNombre = limpio(req.adjuntoNombre());
        String adjuntoUrl = limpio(req.adjuntoUrl());
        if ((adjuntoNombre == null) != (adjuntoUrl == null)) {
            throw new IllegalArgumentException("El adjunto requiere nombre y URL");
        }
        evento.setTitulo(req.titulo().trim());
        evento.setDescripcion(limpio(req.descripcion()));
        evento.setInicio(req.inicio());
        evento.setFin(req.fin());
        evento.setLugar(limpio(req.lugar()));
        evento.setCategoria(req.categoria());
        evento.setColor(req.color().toUpperCase(Locale.ROOT));
        evento.setEstado(req.estado());
        evento.setPublicarEn(req.estado() == EventoCalendario.Estado.PROGRAMADO ? req.publicarEn() : null);
        evento.setAdjuntoNombre(adjuntoNombre);
        evento.setAdjuntoUrl(adjuntoUrl);
    }

    private void notificarPublicacion(EventoCalendario evento) {
        String fecha = evento.getInicio().atZoneSameInstant(ZONA).format(FECHA_NOTIFICACION);
        String mensaje = "Revisa tu calendario: tienes una nueva actividad. \""
                + evento.getTitulo() + "\" será el " + fecha + ".";
        notificaciones.crearParaRoles(
                ROLES_NOTIFICADOS, Notificacion.TipoNotificacion.CALENDARIO, mensaje);
    }

    private List<Tarea> tareasVisibles(OffsetDateTime desde, OffsetDateTime hasta, Authentication auth) {
        if (!tieneRol(auth, "ESTUDIANTE")) return List.of();
        Usuario usuario = usuarioActual(auth);
        return estudiantes.findByUsuarioId(usuario.getId())
                .filter(Estudiante::isActivo)
                .filter(estudiante -> estudiante.getParalelo() != null)
                .map(estudiante -> tareas.calendarioPendienteEstudiante(
                        estudiante.getId(), estudiante.getParalelo().getId(),
                        EntregaTarea.EstadoEntrega.PENDIENTE, desde, hasta))
                .orElseGet(List::of);
    }

    private List<RecursoAcademico> recursosVisibles(OffsetDateTime desde, OffsetDateTime hasta, Authentication auth) {
        if (tieneRolAdministrativo(auth)) return recursos.calendarioAdmin(desde, hasta);
        if (tieneRol(auth, "DOCENTE")) return recursos.calendarioDocente(auth.getName(), desde, hasta);
        List<Integer> paralelos = paralelosFamilia(auth);
        return paralelos.isEmpty() ? List.of() : recursos.calendarioParalelos(paralelos, desde, hasta);
    }

    private List<Integer> paralelosFamilia(Authentication auth) {
        Usuario usuario = usuarioActual(auth);
        List<Estudiante> propios;
        if (tieneRol(auth, "ESTUDIANTE")) {
            propios = estudiantes.findByUsuarioId(usuario.getId()).map(List::of).orElse(List.of());
        } else if (tieneRol(auth, "REPRESENTANTE")) {
            propios = representantes.findByUsuarioId(usuario.getId())
                    .map(r -> estudiantes.findByRepresentanteIdAndActivoTrue(r.getId())).orElse(List.of());
        } else {
            return List.of();
        }
        return propios.stream().filter(Estudiante::isActivo).map(Estudiante::getParalelo)
                .filter(Objects::nonNull).map(Paralelo::getId).distinct().toList();
    }

    private CalendarioResponses.CalendarioItemResponse eventoResponse(EventoCalendario e,
                                                                  List<EventoCalendarioAdjunto> archivos) {
        List<CalendarioResponses.AdjuntoResponse> adjuntos = new ArrayList<>();
        if (e.getAdjuntoUrl() != null) {
            adjuntos.add(new CalendarioResponses.AdjuntoResponse(null, e.getAdjuntoNombre(), e.getAdjuntoUrl()));
        }
        archivos.stream().map(this::adjuntoResponse).forEach(adjuntos::add);
        return new CalendarioResponses.CalendarioItemResponse(
                "evento-" + e.getId(), e.getId(), "INSTITUCIONAL", e.getTitulo(), e.getDescripcion(),
                e.getInicio(), e.getFin(), e.getLugar(), e.getCategoria().name(), e.getColor(), e.getEstado().name(),
                e.getPublicarEn(), e.getCreador().nombreCompleto(), e.getCreadoEn(), null, null, null, null, adjuntos);
    }

    private CalendarioResponses.CalendarioItemResponse fechaSistemaResponse(FechasEcuadorService.FechaSistema f) {
        OffsetDateTime inicio = f.fecha().atStartOfDay(ZONA).toOffsetDateTime();
        return new CalendarioResponses.CalendarioItemResponse(
                "ecuador-" + f.fecha() + "-" + Math.abs(f.titulo().hashCode()), null, f.tipo(), f.titulo(), f.descripcion(),
                inicio, inicio.plusDays(1).minusNanos(1), "Ecuador", f.tipo(),
                "FERIADO".equals(f.tipo()) ? "#C62828" : "#8A5A00", "PUBLICADO", null, "Sistema", null,
                null, null, null, null, List.of());
    }

    private CalendarioResponses.CalendarioItemResponse tareaResponse(Tarea t, List<TareaAdjunto> archivos, boolean evaluacion) {
        List<CalendarioResponses.AdjuntoResponse> adjuntos = archivos.stream()
                .map(a -> new CalendarioResponses.AdjuntoResponse(null, a.getNombre(),
                        "/api/tareas/adjuntos/" + a.getId() + "/descarga"))
                .toList();
        return new CalendarioResponses.CalendarioItemResponse(
                "tarea-" + t.getId(), null, evaluacion ? "EVALUACION" : "TAREA", t.getTitulo(), t.getDescripcion(),
                t.getFechaLimite(), t.getFechaLimite(), null, "ACADEMICO", "#7B1FA2", "PUBLICADO", null, "Docente", t.getCreadoEn(),
                t.getAsignacion().getMateria().getNombre(), t.getAsignacion().getDocente().getUsuario().nombreCompleto(),
                t.getId(), evaluacion ? "/evaluaciones?asignacion=" + t.getAsignacion().getId() : "/tareas?item=" + t.getId(), adjuntos);
    }

    private CalendarioResponses.CalendarioItemResponse recursoResponse(RecursoAcademico r) {
        List<CalendarioResponses.AdjuntoResponse> adjuntos = r.getArchivoNombreOriginal() == null ? List.of()
                : List.of(new CalendarioResponses.AdjuntoResponse(null, r.getArchivoNombreOriginal(),
                        "/api/recursos-academicos/" + r.getId() + "/descarga"));
        return new CalendarioResponses.CalendarioItemResponse(
                "recurso-" + r.getId(), null, "RECURSO", r.getNombre(), r.getDescripcion(),
                r.getFechaLimite(), r.getFechaLimite(), null, "ACADEMICO", "#00838F", "PUBLICADO", null, "Docente", r.getCreadoEn(),
                r.getAsignacion().getMateria().getNombre(), r.getAsignacion().getDocente().getUsuario().nombreCompleto(),
                r.getId(), "/grades?asignacion=" + r.getAsignacion().getId(), adjuntos);
    }

    private Usuario usuarioActual(Authentication auth) {
        return usuarios.findByEmail(auth.getName())
                .orElseThrow(() -> new NoSuchElementException("El usuario autenticado no existe"));
    }

    private CalendarioResponses.AdjuntoResponse adjuntoResponse(EventoCalendarioAdjunto adjunto) {
        return new CalendarioResponses.AdjuntoResponse(adjunto.getId(), adjunto.getNombre(),
                "/api/calendario/adjuntos/" + adjunto.getId() + "/descarga");
    }

    private void exigirEventoVisible(EventoCalendario evento, Authentication auth) {
        if (tieneRolAdministrativo(auth)) return;
        boolean visible = evento.getEstado() == EventoCalendario.Estado.PUBLICADO
                || evento.getEstado() == EventoCalendario.Estado.CANCELADO
                || (evento.getEstado() == EventoCalendario.Estado.PROGRAMADO
                    && evento.getPublicarEn() != null
                    && !evento.getPublicarEn().isAfter(OffsetDateTime.now(ZONA)));
        if (!visible) throw new AccessDeniedException("No tiene permisos para consultar este archivo");
    }

    private boolean tieneRol(Authentication auth, String rol) {
        return auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_" + rol));
    }

    private boolean tieneRolAdministrativo(Authentication auth) {
        return tieneRol(auth, "ADMIN") || tieneRol(auth, "SUPER_ADMIN");
    }

    private void validarRango(LocalDate desde, LocalDate hasta) {
        if (hasta.isBefore(desde)) throw new IllegalArgumentException("La fecha final no puede ser anterior a la inicial");
        if (ChronoUnit.DAYS.between(desde, hasta) > MAX_DIAS_CONSULTA) {
            throw new IllegalArgumentException("El rango máximo del calendario es de 370 días");
        }
    }

    private String limpio(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
