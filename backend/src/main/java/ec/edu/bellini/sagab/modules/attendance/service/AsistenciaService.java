package ec.edu.bellini.sagab.modules.attendance.service;

import ec.edu.bellini.sagab.modules.attendance.dto.request.AsistenciaRequests;
import ec.edu.bellini.sagab.modules.attendance.dto.response.AsistenciaResponses;

import ec.edu.bellini.sagab.modules.academic.service.AsignacionDocenteService;
import ec.edu.bellini.sagab.modules.students.service.EstudianteService;

import ec.edu.bellini.sagab.modules.attendance.entity.Asistencia;
import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.attendance.repository.AsistenciaRepository;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class AsistenciaService {

    private final AsistenciaRepository asistencias;
    private final EstudianteRepository estudiantes;
    private final UsuarioRepository usuarios;
    private final EstudianteService estudianteService;
    private final AsignacionDocenteService asignacionDocenteService;

    public AsistenciaService(AsistenciaRepository a, EstudianteRepository e, UsuarioRepository u,
                             EstudianteService estudianteService, AsignacionDocenteService asignacionDocenteService) {
        this.asistencias = a; this.estudiantes = e; this.usuarios = u;
        this.estudianteService = estudianteService;
        this.asignacionDocenteService = asignacionDocenteService;
    }

    /**
     * Registro diario por paralelo (RF-04). Devuelve además los estudiantes
     * que acumulan 3+ ausencias injustificadas consecutivas (alerta DECE, RF-05).
     */
    @Transactional
    public Map<String, Object> registrar(AsistenciaRequests.RegistroDiarioRequest req, Authentication auth) {
        asignacionDocenteService.exigirDocenteDelParalelo(req.idParalelo(), auth);
        LocalDate fecha = req.fecha() != null ? req.fecha() : LocalDate.now();
        if (fecha.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("No se puede registrar asistencia en una fecha futura");
        }

        List<Long> idsEstudiantes = req.marcas().stream().map(AsistenciaRequests.MarcaRequest::idEstudiante).toList();
        if (new HashSet<>(idsEstudiantes).size() != idsEstudiantes.size()) {
            throw new IllegalArgumentException("No se puede registrar dos veces al mismo estudiante en una fecha");
        }
        Map<Long, Estudiante> estudiantesPorId = estudiantes.findAllById(idsEstudiantes).stream()
                .collect(Collectors.toMap(Estudiante::getId, e -> e));
        for (Long idEstudiante : idsEstudiantes) {
            Estudiante est = estudiantesPorId.get(idEstudiante);
            if (est == null) {
                throw new NoSuchElementException("Estudiante no existe: " + idEstudiante);
            }
            if (est.getParalelo() == null || !Objects.equals(est.getParalelo().getId(), req.idParalelo())) {
                throw new IllegalArgumentException(
                        "El estudiante " + idEstudiante + " no pertenece al paralelo indicado");
            }
        }

        Long idUsuario = usuarios.findByEmail(auth.getName()).orElseThrow().getId();
        Map<Long, Asistencia> existentesPorEstudiante = asistencias.findByIdParaleloAndFecha(req.idParalelo(), fecha)
                .stream()
                .collect(Collectors.toMap(x -> x.getEstudiante().getId(), x -> x));

        var alertas = new ArrayList<Map<String, Object>>();
        List<Asistencia> paraGuardar = new ArrayList<>();
        for (AsistenciaRequests.MarcaRequest m : req.marcas()) {
            Estudiante est = estudiantesPorId.get(m.idEstudiante());
            Asistencia a = existentesPorEstudiante.getOrDefault(m.idEstudiante(), new Asistencia());
            a.setEstudiante(est);
            a.setIdParalelo(req.idParalelo());
            a.setFecha(fecha);
            a.setEstado(m.estado());
            a.setJustificacion(m.justificacion());
            a.setRegistradoPor(idUsuario);
            paraGuardar.add(a);
        }
        asistencias.saveAll(paraGuardar);

        Map<Long, Long> consecutivasPorEstudiante = asistencias
                .contarAusenciasConsecutivasPorParalelo(req.idParalelo()).stream()
                .collect(Collectors.toMap(
                        AsistenciaRepository.AusenciasConsecutivasProjection::getIdEstudiante,
                        AsistenciaRepository.AusenciasConsecutivasProjection::getConsecutivas));
        for (AsistenciaRequests.MarcaRequest m : req.marcas()) {
            long consecutivas = consecutivasPorEstudiante.getOrDefault(m.idEstudiante(), 0L);
            if (m.estado() == Asistencia.EstadoAsistencia.AUSENCIA_INJUSTIFICADA && consecutivas >= 3) {
                Estudiante est = estudiantesPorId.get(m.idEstudiante());
                alertas.add(Map.of("idEstudiante", est.getId(),
                                   "estudiante", est.nombreCompleto(),
                                   "ausenciasConsecutivas", consecutivas));
            }
        }
        return Map.of("fecha", fecha, "registrados", req.marcas().size(), "alertasDece", alertas);
    }

    /** Registro de un paralelo en una fecha, con el nombre del estudiante ya resuelto (evita entidades lazy en la respuesta). */
    @Transactional(readOnly = true)
    public List<AsistenciaResponses.RegistroParaleloResponse> porParalelo(Integer idParalelo, LocalDate fecha, Authentication auth) {
        asignacionDocenteService.exigirDocenteDelParalelo(idParalelo, auth);
        List<Asistencia> registros = asistencias.findByIdParaleloAndFecha(idParalelo, fecha != null ? fecha : LocalDate.now());
        List<Long> idsEstudiantes = registros.stream().map(a -> a.getEstudiante().getId()).distinct().toList();
        Map<Long, Estudiante> estudiantesPorId = estudiantes.findAllById(idsEstudiantes).stream()
                .collect(Collectors.toMap(Estudiante::getId, e -> e));

        return registros.stream()
                .map(a -> new AsistenciaResponses.RegistroParaleloResponse(
                        a.getEstudiante().getId(), estudiantesPorId.get(a.getEstudiante().getId()).nombreCompleto(),
                        a.getEstado(), a.getJustificacion()))
                .toList();
    }

    /** Ausencias injustificadas consecutivas de cada estudiante del paralelo (alerta DECE en la tabla de registro). */
    @Transactional(readOnly = true)
    public Map<Long, Long> consecutivasPorParalelo(Integer idParalelo, Authentication auth) {
        asignacionDocenteService.exigirDocenteDelParalelo(idParalelo, auth);
        return asistencias.contarAusenciasConsecutivasPorParalelo(idParalelo).stream()
                .collect(Collectors.toMap(
                        AsistenciaRepository.AusenciasConsecutivasProjection::getIdEstudiante,
                        AsistenciaRepository.AusenciasConsecutivasProjection::getConsecutivas));
    }

    /** Historial de asistencia de un estudiante (últimos 6 meses por defecto) — Portal Familiar. */
    @Transactional(readOnly = true)
    public List<AsistenciaResponses.RegistroResponse> porEstudiante(Long idEstudiante, LocalDate desde, LocalDate hasta,
                                                                Authentication auth) {
        if (!estudianteService.esPropio(idEstudiante, auth)) {
            throw new AccessDeniedException("No autorizado para consultar este estudiante");
        }
        LocalDate d = desde != null ? desde : LocalDate.now().minusMonths(6);
        LocalDate h = hasta != null ? hasta : LocalDate.now();
        return asistencias.findByEstudianteIdAndFechaBetweenOrderByFechaDesc(idEstudiante, d, h).stream()
                .map(a -> new AsistenciaResponses.RegistroResponse(a.getFecha(), a.getEstado(), a.getJustificacion()))
                .toList();
    }

    /** Drill-down "Ausencias" del Dashboard. ADMIN/AUDITOR/DECE consultan el ámbito
     * institucional; DOCENTE queda acotado en la propia consulta a los paralelos de sus
     * asignaciones. El ámbito no depende de que el cliente envíe correctamente los filtros. */
    @Transactional(readOnly = true)
    public List<AsistenciaResponses.ReporteAusenciaResponse> reporteAusencias(LocalDate desde, LocalDate hasta,
                                                                          Integer idParalelo, String curso,
                                                                          Authentication auth) {
        String docenteEmail = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_DOCENTE"))
                ? auth.getName() : null;
        return asistencias.reporteAusencias(desde, hasta, idParalelo, curso, docenteEmail).stream()
                .map(p -> new AsistenciaResponses.ReporteAusenciaResponse(
                        p.getIdAsistencia(), p.getIdEstudiante(), p.getEstudiante(), p.getCurso(), p.getParalelo(),
                        p.getFecha(), p.getEstado(), p.getJustificacion(), p.getRegistradoPor()))
                .toList();
    }
}
