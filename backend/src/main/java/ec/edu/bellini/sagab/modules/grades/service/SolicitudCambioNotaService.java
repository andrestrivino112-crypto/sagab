package ec.edu.bellini.sagab.modules.grades.service;

import ec.edu.bellini.sagab.modules.grades.dto.request.CalificacionRequests;
import ec.edu.bellini.sagab.modules.grades.dto.response.CalificacionResponses;

import ec.edu.bellini.sagab.modules.academic.service.AsignacionDocenteService;
import ec.edu.bellini.sagab.modules.notifications.service.NotificacionService;

import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import ec.edu.bellini.sagab.modules.notifications.entity.Notificacion;
import ec.edu.bellini.sagab.modules.grades.entity.SolicitudCambioNota;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.activities.repository.EntregaTareaRepository;
import ec.edu.bellini.sagab.modules.grades.repository.SolicitudCambioNotaRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.NoSuchElementException;

@Service
public class SolicitudCambioNotaService {
    private final SolicitudCambioNotaRepository solicitudes;
    private final EntregaTareaRepository entregas;
    private final UsuarioRepository usuarios;
    private final AsignacionDocenteService asignacionDocenteService;
    private final CalificacionService calificacionService;
    private final NotificacionService notificacionService;

    public SolicitudCambioNotaService(SolicitudCambioNotaRepository solicitudes,
                                      EntregaTareaRepository entregas,
                                      UsuarioRepository usuarios,
                                      AsignacionDocenteService asignacionDocenteService,
                                      CalificacionService calificacionService,
                                      NotificacionService notificacionService) {
        this.solicitudes = solicitudes;
        this.entregas = entregas;
        this.usuarios = usuarios;
        this.asignacionDocenteService = asignacionDocenteService;
        this.calificacionService = calificacionService;
        this.notificacionService = notificacionService;
    }

    @Transactional
    public CalificacionResponses.SolicitudCambioResponse solicitar(
            CalificacionRequests.CrearSolicitudCambioRequest req, Authentication auth) {
        EntregaTarea entrega = entregas.findByIdForUpdate(req.idEntrega())
                .orElseThrow(() -> new NoSuchElementException("La actividad calificada no existe"));
        asignacionDocenteService.exigirDueñoDeAsignacion(entrega.getTarea().getAsignacion(), auth);
        if (entrega.getEstado() != EntregaTarea.EstadoEntrega.REVISADO || entrega.getNota() == null) {
            throw new IllegalArgumentException("Solo se puede solicitar el cambio de una actividad ya calificada");
        }
        if (entrega.getNota().compareTo(req.notaSolicitada()) == 0) {
            throw new IllegalArgumentException("La nota solicitada debe ser diferente de la nota actual");
        }
        if (solicitudes.existsByEntregaIdAndEstado(entrega.getId(), SolicitudCambioNota.EstadoSolicitud.PENDIENTE)) {
            throw new IllegalArgumentException("Ya existe una solicitud pendiente para esta actividad");
        }

        Usuario docente = usuarios.findByEmail(auth.getName())
                .orElseThrow(() -> new NoSuchElementException("No se encontró la cuenta docente"));
        SolicitudCambioNota solicitud = new SolicitudCambioNota();
        solicitud.setEntrega(entrega);
        solicitud.setNotaActual(entrega.getNota());
        solicitud.setNotaSolicitada(req.notaSolicitada());
        solicitud.setMotivo(req.motivo().trim());
        solicitud.setSolicitadoPor(docente);
        solicitud = solicitudes.save(solicitud);

        String materia = entrega.getTarea().getAsignacion().getMateria().getNombre();
        notificacionService.crearParaRoles(List.of("ADMIN", "SUPER_ADMIN"),
                Notificacion.TipoNotificacion.SISTEMA,
                "Nueva solicitud de cambio de nota en " + materia + " enviada por "
                        + docente.nombreCompleto() + ".");
        return toResponse(solicitud);
    }

    @Transactional(readOnly = true)
    public List<CalificacionResponses.SolicitudCambioResponse> mias(Authentication auth) {
        Long idUsuario = usuarios.findByEmail(auth.getName()).orElseThrow().getId();
        return solicitudes.findBySolicitadoPorIdOrderBySolicitadoEnDesc(idUsuario).stream()
                .map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<CalificacionResponses.SolicitudCambioResponse> listarSecretaria(String estado) {
        List<SolicitudCambioNota> lista;
        if (estado == null || estado.isBlank()) {
            lista = solicitudes.findTop200ByOrderBySolicitadoEnDesc();
        } else {
            SolicitudCambioNota.EstadoSolicitud filtro;
            try {
                filtro = SolicitudCambioNota.EstadoSolicitud.valueOf(estado.trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Estado de solicitud inválido");
            }
            lista = solicitudes.findByEstadoOrderBySolicitadoEnAsc(filtro);
        }
        return lista.stream().map(this::toResponse).toList();
    }

    @Transactional
    public CalificacionResponses.SolicitudCambioResponse resolver(Long idSolicitud,
            CalificacionRequests.ResolverSolicitudCambioRequest req, Authentication auth) {
        SolicitudCambioNota solicitud = solicitudes.findByIdForUpdate(idSolicitud)
                .orElseThrow(() -> new NoSuchElementException("La solicitud no existe"));
        if (solicitud.getEstado() != SolicitudCambioNota.EstadoSolicitud.PENDIENTE) {
            throw new IllegalArgumentException("La solicitud ya fue resuelta");
        }
        if ("RECHAZAR".equals(req.decision()) && (req.respuesta() == null || req.respuesta().trim().isEmpty())) {
            throw new IllegalArgumentException("Debe indicar el motivo del rechazo");
        }
        EntregaTarea entrega = entregas.findByIdForUpdate(solicitud.getEntrega().getId())
                .orElseThrow(() -> new NoSuchElementException("La actividad de la solicitud ya no existe"));
        if (entrega.getNota() == null || entrega.getNota().compareTo(solicitud.getNotaActual()) != 0) {
            throw new IllegalArgumentException("La nota cambió después de crear la solicitud; no se puede resolver automáticamente");
        }

        Usuario secretaria = usuarios.findByEmail(auth.getName()).orElseThrow();
        boolean aprobar = "APROBAR".equals(req.decision());
        solicitud.setEstado(aprobar ? SolicitudCambioNota.EstadoSolicitud.APROBADA
                : SolicitudCambioNota.EstadoSolicitud.RECHAZADA);
        solicitud.setResueltoPor(secretaria);
        solicitud.setResueltoEn(OffsetDateTime.now());
        solicitud.setRespuesta(req.respuesta() == null || req.respuesta().isBlank()
                ? (aprobar ? "Cambio aprobado por Secretaría" : null)
                : req.respuesta().trim());

        String materia = entrega.getTarea().getAsignacion().getMateria().getNombre();
        if (aprobar) {
            entrega.setNota(solicitud.getNotaSolicitada());
            entrega.setFechaRevision(OffsetDateTime.now());
            entregas.save(entrega);
            calificacionService.sincronizarDesdeActividades(entrega, secretaria.getId());
            notificacionService.notificarActividadCalificada(entrega.getEstudiante(), materia,
                    entrega.getTarea().getTitulo(), entrega.getNota());
        }
        solicitudes.save(solicitud);

        notificacionService.crearGenerica(solicitud.getSolicitadoPor().getId(),
                Notificacion.TipoNotificacion.SISTEMA,
                "Secretaría " + (aprobar ? "aprobó" : "rechazó") + " la solicitud de cambio de nota de \""
                        + entrega.getTarea().getTitulo() + "\" en " + materia + ".");
        return toResponse(solicitud);
    }

    private CalificacionResponses.SolicitudCambioResponse toResponse(SolicitudCambioNota solicitud) {
        EntregaTarea entrega = solicitud.getEntrega();
        return new CalificacionResponses.SolicitudCambioResponse(
                solicitud.getId(), entrega.getId(), entrega.getTarea().getTitulo(),
                entrega.getEstudiante().nombreCompleto(),
                entrega.getTarea().getAsignacion().getParalelo().etiqueta(),
                entrega.getTarea().getAsignacion().getMateria().getNombre(),
                entrega.getTarea().getParcial(), solicitud.getNotaActual(), solicitud.getNotaSolicitada(),
                solicitud.getMotivo(), solicitud.getEstado().name(), solicitud.getSolicitadoPor().nombreCompleto(),
                solicitud.getSolicitadoEn(),
                solicitud.getResueltoPor() != null ? solicitud.getResueltoPor().nombreCompleto() : null,
                solicitud.getResueltoEn(), solicitud.getRespuesta());
    }
}
