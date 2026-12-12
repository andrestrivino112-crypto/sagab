package ec.edu.bellini.sagab.modules.evaluations.service;

import ec.edu.bellini.sagab.modules.evaluations.repository.EvaluationJobsRepository;
import ec.edu.bellini.sagab.modules.notifications.entity.Notificacion;
import ec.edu.bellini.sagab.modules.notifications.service.NotificacionService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class EvaluationMaintenanceService {
    private final EvaluationJobsRepository jobs;
    private final NotificacionService notificaciones;
    public EvaluationMaintenanceService(EvaluationJobsRepository jobs, NotificacionService notificaciones) {
        this.jobs=jobs; this.notificaciones=notificaciones;
    }
    @Transactional public void programarRecordatorios() { jobs.programarRecordatorios(); }
    @Transactional public void fallo(String tipo,Long id,Exception error) { jobs.fallo(tipo,id,error.getClass().getSimpleName()); }
    @Transactional public void resuelto(String tipo,Long id) { jobs.resuelto(tipo,id); }
    @Transactional public void falloAviso(Long id) { jobs.falloAviso(id); }
    @Transactional public void enviarAviso(Long id) {
        var pendiente=jobs.aviso(id);
        if(pendiente.isEmpty())return;
        var aviso=pendiente.get();
        if(aviso.vigente()) notificaciones.crearGenerica(aviso.destinatario(),Notificacion.TipoNotificacion.SISTEMA,
                ("APERTURA".equals(aviso.tipo())?"Próxima evaluación: ":"Tu evaluación está próxima a cerrar: ")+aviso.titulo()+". Consulta Evaluaciones.");
        jobs.finalizarAviso(id,aviso.vigente());
    }
    @Transactional(readOnly=true) public List<Map<String,Object>> estados(Authentication auth) { exigirAdmin(auth); return jobs.estados(); }
    @Transactional public void reintentar(String tipo,Long id,Authentication auth) {
        exigirAdmin(auth);
        if(!List.of("INTENTO","PARTICIPANTE").contains(tipo))throw new IllegalArgumentException("Tipo de trabajo inválido");
        jobs.reintentar(tipo,id);
    }
    private void exigirAdmin(Authentication auth) {
        if(auth==null || auth.getAuthorities().stream().noneMatch(a->a.getAuthority().equals("ROLE_SUPER_ADMIN"))) throw new AccessDeniedException("Acceso denegado");
    }
}
