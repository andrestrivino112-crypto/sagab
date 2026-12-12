package ec.edu.bellini.sagab.modules.virtualclassrooms.service;

import ec.edu.bellini.sagab.modules.virtualclassrooms.dto.request.AulaVirtualRequests;
import ec.edu.bellini.sagab.modules.virtualclassrooms.dto.response.AulaVirtualResponses;

import ec.edu.bellini.sagab.modules.academic.entity.AsignacionDocente;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;

import ec.edu.bellini.sagab.modules.virtualclassrooms.entity.ClaseVirtual;
import ec.edu.bellini.sagab.modules.virtualclassrooms.repository.ClaseVirtualRepository;
import ec.edu.bellini.sagab.modules.virtualclassrooms.repository.AulaVirtualOperationsRepository;
import ec.edu.bellini.sagab.modules.virtualclassrooms.repository.AulaVirtualOperationsRepository.Resumen;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import ec.edu.bellini.sagab.modules.academic.service.AcademicAccess;
import ec.edu.bellini.sagab.modules.academic.service.AcademicAccess.Scope;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Casos de uso del módulo; los datos académicos siguen en sus entidades existentes. */
@Service
public class AulaVirtualService {
    private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");
    private final ClaseVirtualRepository clases;
    private final AcademicAccess academico;
    private final VideoconferenciaProvider video;
    private final AulaVirtualRecordatorioService recordatorios;
    private final AulaVirtualOperationsRepository operaciones;

    public AulaVirtualService(ClaseVirtualRepository clases, AcademicAccess academico,
            VideoconferenciaProvider video, AulaVirtualRecordatorioService recordatorios,
            AulaVirtualOperationsRepository operaciones) {
        this.clases = clases; this.academico = academico; this.video = video;
        this.recordatorios = recordatorios; this.operaciones = operaciones;
    }

    @Transactional(readOnly = true)
    public List<AulaVirtualResponses.ClaseResponse> listar(LocalDate desde, LocalDate hasta, Long idAsignacion,
            Long idEstudiante, Authentication auth) {
        if (desde == null || hasta == null || hasta.isBefore(desde)
                || ChronoUnit.DAYS.between(desde, hasta) > 370) {
            throw new IllegalArgumentException("Consulte un rango de hasta 370 días");
        }
        Scope alcance = alcance(auth, idEstudiante);
        List<ClaseVirtual> visibles = clases.enRango(desde.atStartOfDay(ZONA).toOffsetDateTime(),
                        hasta.plusDays(1).atStartOfDay(ZONA).toOffsetDateTime()).stream()
                .filter(c -> idAsignacion == null || c.getAsignacion().getId().equals(idAsignacion))
                .filter(c -> visible(c, alcance)).toList();
        Map<Long, Resumen> resumen = operaciones.resumen(visibles.stream().map(ClaseVirtual::getId).toList());
        return visibles.stream().map(c -> response(c, resumen.get(c.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public AulaVirtualResponses.ClaseResponse consultar(Long id, Authentication auth) {
        ClaseVirtual clase = obtener(id);
        exigirVisible(clase, alcance(auth, null));
        return response(clase, operaciones.resumen(List.of(id)).get(id));
    }

    @Transactional
    public AulaVirtualResponses.ClaseResponse crear(AulaVirtualRequests.GuardarClaseRequest req, Authentication auth) {
        AsignacionDocente asignacion = asignacion(req.idAsignacion(), auth);
        validarFechas(req.inicio(), req.fin());
        ClaseVirtual clase = new ClaseVirtual();
        clase.setAsignacion(asignacion); clase.setTitulo(req.titulo().trim());
        clase.setDescripcion(limpio(req.descripcion())); clase.setInicio(req.inicio()); clase.setFin(req.fin());
        clase.setSala("sagab-" + UUID.randomUUID()); clase.setCreadoPor(usuario(auth).getId());
        clases.saveAndFlush(clase);
        recordatorios.programar(clase);
        return response(clase, new Resumen(0, "PENDIENTE"));
    }

    @Transactional
    public AulaVirtualResponses.ClaseResponse editar(Long id, AulaVirtualRequests.GuardarClaseRequest req,
            Authentication auth) {
        ClaseVirtual clase = bloquear(id);
        exigirGestor(clase, auth); exigirVersion(clase, req.version());
        if (!clase.getEstado().equals("PROGRAMADA") || !clase.getInicio().isAfter(OffsetDateTime.now())) {
            throw new IllegalArgumentException("Solo se pueden reprogramar clases futuras y no canceladas");
        }
        // Cambiar la asignación de una sesión ya anunciada expondría el historial a otro curso.
        if (!clase.getAsignacion().getId().equals(req.idAsignacion())) {
            throw new IllegalArgumentException("Cree otra clase para una asignación diferente");
        }
        validarFechas(req.inicio(), req.fin());
        long versionAnterior = clase.getVersion();
        clase.setTitulo(req.titulo().trim()); clase.setDescripcion(limpio(req.descripcion()));
        clase.setInicio(req.inicio()); clase.setFin(req.fin());
        clases.flush();
        if (clase.getVersion() != versionAnterior) recordatorios.programar(clase);
        return response(clase, operaciones.resumen(List.of(id)).get(id));
    }

    @Transactional
    public AulaVirtualResponses.ClaseResponse cancelar(Long id, Long version, Authentication auth) {
        ClaseVirtual clase = bloquear(id);
        exigirGestor(clase, auth);
        if (clase.getEstado().equals("CANCELADA")) return response(clase, operaciones.resumen(List.of(id)).get(id));
        exigirVersion(clase, version);
        clase.setEstado("CANCELADA"); clases.flush(); recordatorios.cancelar(id);
        return response(clase, operaciones.resumen(List.of(id)).get(id));
    }

    @Transactional
    public AulaVirtualResponses.ClaseResponse actividad(Long id, String actividad, Authentication auth) {
        ClaseVirtual clase = bloquear(id); exigirGestor(clase, auth);
        clase.setActividadPosterior(actividad.trim()); clases.flush();
        return response(clase, operaciones.resumen(List.of(id)).get(id));
    }

    @Transactional
    public void reintentarRecordatorios(Long id, Authentication auth) {
        ClaseVirtual clase=bloquear(id);exigirGestor(clase,auth);
        if(clase.getEstado().equals("CANCELADA") || !clase.getFin().isAfter(OffsetDateTime.now()))throw new IllegalArgumentException("La clase ya no admite recordatorios");
        recordatorios.reintentar(clase);
    }

    @Transactional
    public AulaVirtualResponses.AccesoResponse acceso(Long id, Authentication auth) {
        ClaseVirtual clase = bloquear(id);
        Scope alcance = alcance(auth, null); exigirVisible(clase, alcance);
        boolean moderador = alcance.admin() || esDocente(clase, alcance);
        if (!moderador && !rol(auth, "ESTUDIANTE")) {
            throw new AccessDeniedException("Solo los participantes académicos pueden ingresar a la sesión");
        }
        Instant ahora = Instant.now();
        if (clase.getEstado().equals("CANCELADA") || ahora.isBefore(clase.getInicio().toInstant().minusSeconds(900))
                || !ahora.isBefore(clase.getFin().toInstant())) {
            throw new IllegalArgumentException("La clase no está dentro del horario autorizado de ingreso");
        }
        Instant expira = ahora.plusSeconds(300).isBefore(clase.getFin().toInstant())
                ? ahora.plusSeconds(300) : clase.getFin().toInstant();
        Usuario usuario = usuario(auth);
        AulaVirtualResponses.AccesoResponse acceso = video.emitirAcceso(clase.getSala(), usuario.getId(),
                usuario.nombreCompleto(), moderador, ahora, expira);
        // Evidencia de solicitud de acceso. Nunca implica asistencia ni presencia efectiva.
        operaciones.registrarIngreso(id, usuario.getId());
        return acceso;
    }

    public AulaVirtualResponses.ProveedorResponse proveedor() { return video.estado(); }

    private AsignacionDocente asignacion(Long id, Authentication auth) {
        return academico.asignacionGestionable(id, auth);
    }
    private void exigirGestor(ClaseVirtual c, Authentication auth) {
        academico.exigirGestor(c.getAsignacion(), auth);
    }
    private ClaseVirtual obtener(Long id) { return clases.findById(id)
            .orElseThrow(() -> new NoSuchElementException("La clase no existe")); }
    private ClaseVirtual bloquear(Long id) { return clases.bloquear(id)
            .orElseThrow(() -> new NoSuchElementException("La clase no existe")); }
    private Usuario usuario(Authentication auth) { return academico.usuario(auth); }
    private void exigirVersion(ClaseVirtual c, Long version) {
        if (version == null || version.longValue() != c.getVersion()) {
            throw new IllegalArgumentException("La clase cambió. Actualice los datos antes de guardar");
        }
    }
    private void validarFechas(OffsetDateTime inicio, OffsetDateTime fin) {
        if (inicio == null || fin == null || !fin.isAfter(inicio) || !inicio.isAfter(OffsetDateTime.now())
                || Duration.between(inicio, fin).compareTo(Duration.ofHours(8)) > 0) {
            throw new IllegalArgumentException("Programe una clase futura con duración de hasta 8 horas");
        }
    }

    private Scope alcance(Authentication auth, Long idEstudiante) {
        return academico.alcance(auth, idEstudiante);
    }
    private boolean visible(ClaseVirtual c, Scope a) {
        return a.admin() || esDocente(c, a) || a.paralelos().contains(c.getAsignacion().getParalelo().getId());
    }
    private boolean esDocente(ClaseVirtual c, Scope a) { return a.docente()
            && c.getAsignacion().getDocente().getUsuario().getEmail().equalsIgnoreCase(a.email()); }
    private void exigirVisible(ClaseVirtual c, Scope a) { if (!visible(c,a)) throw new AccessDeniedException("Acceso denegado"); }
    private boolean administrativo(Authentication auth) { return rol(auth,"ADMIN") || rol(auth,"SUPER_ADMIN"); }
    private boolean rol(Authentication auth, String rol) { return auth.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_" + rol)); }
    private String limpio(String s) { return s == null || s.isBlank() ? null : s.trim(); }


    private AulaVirtualResponses.ClaseResponse response(ClaseVirtual c, Resumen resumen) {
        String estado = c.getEstado();
        if (!estado.equals("CANCELADA")) estado = !OffsetDateTime.now().isBefore(c.getFin()) ? "FINALIZADA"
                : !OffsetDateTime.now().isBefore(c.getInicio()) ? "EN_CURSO" : "PROGRAMADA";
        var a = c.getAsignacion();
        return new AulaVirtualResponses.ClaseResponse(c.getId(),a.getId(),c.getTitulo(),c.getDescripcion(),
                c.getInicio(),c.getFin(),estado,a.getMateria().getNombre(),a.getDocente().getUsuario().nombreCompleto(),
                a.getParalelo().etiqueta(),a.getParalelo().getId(),c.getActividadPosterior(),c.getVersion(),
                resumen == null ? 0 : resumen.ingresos(), resumen == null ? "PENDIENTE" : resumen.recordatorio());
    }
}
