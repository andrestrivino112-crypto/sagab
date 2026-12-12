package ec.edu.bellini.sagab.modules.payments.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PaymentAutomationScheduler {
    private static final Logger log=LoggerFactory.getLogger(PaymentAutomationScheduler.class);
    private final PaymentJobsService jobs;
    public PaymentAutomationScheduler(PaymentJobsService jobs) { this.jobs=jobs; }
    @Scheduled(initialDelay=30000,fixedDelayString="${SAGAB_FINANCE_JOB_INTERVAL_MS:60000}")
    public void run() {
        jobs.programar();
        for(String clave:jobs.pendientes()) {
            try { jobs.ejecutar(clave); }
            catch(RuntimeException e) { jobs.fallo(clave);log.warn("Automatización financiera pendiente; reintento persistido"); }
        }
    }
}
