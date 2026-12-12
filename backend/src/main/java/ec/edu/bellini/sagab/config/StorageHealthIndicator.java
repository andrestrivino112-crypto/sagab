package ec.edu.bellini.sagab.config;

import ec.edu.bellini.sagab.modules.storage.service.StorageService;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/** Readiness del almacenamiento privado sin filtrar endpoint, bucket, rutas ni excepciones. */
@Component("sagabStorage")
public class StorageHealthIndicator implements HealthIndicator {

    private final StorageService storage;

    public StorageHealthIndicator(StorageService storage) {
        this.storage = storage;
    }

    @Override
    public Health health() {
        try {
            storage.verificarDisponibilidad();
            return Health.up().build();
        } catch (RuntimeException error) {
            return Health.down().build();
        }
    }
}
