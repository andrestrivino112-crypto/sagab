package ec.edu.bellini.sagab.modules.payments.service;

import ec.edu.bellini.sagab.modules.payments.repository.PaymentJobsRepository;
import ec.edu.bellini.sagab.modules.payments.dto.response.PaymentAutomationResponses.JobStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class PaymentJobsService {
    private final PaymentJobsRepository jobs;
    private final PaymentAutomationService automation;
    public PaymentJobsService(PaymentJobsRepository jobs,PaymentAutomationService automation) { this.jobs=jobs;this.automation=automation; }
    @Transactional public void programar() { jobs.programar(); }
    @Transactional(readOnly=true) public List<String> pendientes() { return jobs.pendientes(); }
    @Transactional public void ejecutar(String clave) {
        var work=jobs.bloquear(clave);if(work.isEmpty())return;
        if(work.get().tipo().equals("PENSION"))automation.runAutomatic(work.get().idPolitica(),java.time.LocalDate.parse(clave.substring(clave.lastIndexOf(':')+1)+"-01"));else automation.reminders();
        jobs.resuelto(clave);
    }
    @Transactional public void fallo(String clave) { jobs.fallo(clave); }
    @Transactional(readOnly=true) public List<JobStatus> estados(Authentication auth) { exigirAdmin(auth);return jobs.estados(); }
    @Transactional public void reintentar(String clave,Authentication auth) { exigirAdmin(auth);jobs.reintentar(clave); }
    private void exigirAdmin(Authentication auth) {
        if(auth==null || !auth.isAuthenticated() || auth.getAuthorities().stream().noneMatch(a->List.of("ROLE_ADMIN","ROLE_SUPER_ADMIN").contains(a.getAuthority())))throw new AccessDeniedException("Acceso denegado");
    }
}
