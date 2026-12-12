package ec.edu.bellini.sagab.modules.payments.service;

import ec.edu.bellini.sagab.modules.payments.repository.ReceiptAnalysisRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReceiptAnalysisScheduler {
    private static final Logger log=LoggerFactory.getLogger(ReceiptAnalysisScheduler.class);
    private final ReceiptAnalysisRepository repository;
    private final ReceiptAnalysisService service;
    public ReceiptAnalysisScheduler(ReceiptAnalysisRepository repository,ReceiptAnalysisService service) { this.repository=repository;this.service=service; }
    @Scheduled(fixedDelayString="${SAGAB_OCR_INTERVAL_MS:60000}",initialDelay=30000)
    public void ejecutar() {
        for(Long id:repository.pendientes()) {
            try { service.analizar(id); }
            catch(RuntimeException error) { service.fallo(id);log.warn("Análisis de comprobante pendiente; reintento persistido"); }
        }
    }
}
