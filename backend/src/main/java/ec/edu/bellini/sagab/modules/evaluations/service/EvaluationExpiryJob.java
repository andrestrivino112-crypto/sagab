package ec.edu.bellini.sagab.modules.evaluations.service;

import ec.edu.bellini.sagab.modules.evaluations.repository.EvaluationJobsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Vencimientos persistidos, reintentos con espera y estado visible para administración. */
@Configuration @EnableScheduling
public class EvaluationExpiryJob {
    private static final Logger log=LoggerFactory.getLogger(EvaluationExpiryJob.class);
    private final EvaluationJobsRepository jobs;
    private final EvaluationService service;
    private final EvaluationMaintenanceService maintenance;
    public EvaluationExpiryJob(EvaluationJobsRepository jobs, EvaluationService service, EvaluationMaintenanceService maintenance) {
        this.jobs=jobs;this.service=service;this.maintenance=maintenance;
    }
    @Scheduled(fixedDelayString="${sagab.evaluaciones.revision-vencimientos-ms:15000}")
    public void cerrar() {
        for(Long id:jobs.intentosVencidos()) {
            try { service.cerrarVencido(id); maintenance.resuelto("INTENTO",id); }
            catch(RuntimeException e) { maintenance.fallo("INTENTO",id,e); log.warn("Finalización de intento pendiente; reintento persistido"); }
        }
        for(Long id:jobs.participantesPorCerrar()) {
            try { service.cerrarParticipante(id); maintenance.resuelto("PARTICIPANTE",id); }
            catch(RuntimeException e) { maintenance.fallo("PARTICIPANTE",id,e); log.warn("Consolidación pendiente; reintento persistido"); }
        }
    }
    @Scheduled(fixedDelayString="${SAGAB_EVALUATION_REMINDER_INTERVAL_MS:60000}",initialDelay=20000)
    public void recordar() {
        maintenance.programarRecordatorios();
        for(Long id:jobs.recordatoriosPendientes()) {
            try { maintenance.enviarAviso(id); }
            catch(RuntimeException e) { maintenance.falloAviso(id); log.warn("Aviso académico pendiente; reintento persistido"); }
        }
    }
}
