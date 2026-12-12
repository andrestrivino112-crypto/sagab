package ec.edu.bellini.sagab.modules.virtualclassrooms.service;

import ec.edu.bellini.sagab.modules.notifications.entity.Notificacion;
import ec.edu.bellini.sagab.modules.virtualclassrooms.entity.ClaseVirtual;
import ec.edu.bellini.sagab.modules.notifications.service.NotificacionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ec.edu.bellini.sagab.modules.virtualclassrooms.repository.AulaRecordatorioRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/** Cola persistente: el envío y su confirmación comparten transacción con la notificación. */
@Service
public class AulaVirtualRecordatorioService {
    private static final Logger log = LoggerFactory.getLogger(AulaVirtualRecordatorioService.class);
    private final AulaRecordatorioRepository repository;
    private final NotificacionService notificaciones;
    private final TransactionTemplate transaccion;

    public AulaVirtualRecordatorioService(AulaRecordatorioRepository repository, NotificacionService notificaciones,
                                          PlatformTransactionManager transactionManager) {
        this.repository = repository; this.notificaciones = notificaciones;
        this.transaccion = new TransactionTemplate(transactionManager);
    }

    /** Se invoca dentro de la transacción de la clase; una reprogramación invalida solo trabajos pendientes. */
    public void programar(ClaseVirtual clase) {
        repository.programar(clase);
    }

    public void reintentar(ClaseVirtual clase) { repository.reintentar(clase.getId(),clase.getVersion()); }

    public void cancelar(Long idClase) {
        repository.cancelar(idClase);
    }

    @Scheduled(fixedDelayString = "${SAGAB_CLASSROOM_REMINDER_INTERVAL_MS:60000}", initialDelay = 30000)
    public void procesarPendientes() {
        List<Long> pendientes = repository.pendientes();
        for (Long id : pendientes) {
            try { transaccion.executeWithoutResult(status -> enviar(id)); }
            catch (RuntimeException error) {
                // El mensaje/stack del proveedor no se persiste ni imprime: puede contener datos personales.
                log.warn("Falló un recordatorio de aula virtual; se programará reintento");
                transaccion.executeWithoutResult(status -> repository.registrarFallo(id));
            }
        }
    }

    private void enviar(Long id) {
        List<Map<String,Object>> trabajos = repository.trabajo(id);
        if (trabajos.isEmpty()) return;
        Map<String,Object> trabajo = trabajos.get(0);
        Long destinatario = ((Number)trabajo.get("id_destinatario")).longValue();
        boolean vigente = !"CANCELADA".equals(trabajo.get("estado_clase"))
                && "ACTIVO".equals(trabajo.get("estado_usuario")) && trabajo.get("eliminada_en") == null
                && fecha(trabajo.get("fin")).isAfter(OffsetDateTime.now());
        boolean miembro = destinatario.equals(((Number)trabajo.get("usuario_docente")).longValue())
                || repository.estudianteDelCurso(destinatario, trabajo.get("id_paralelo"));
        if (!vigente || !miembro) {
            repository.cancelarTrabajo(id);
            return;
        }
        String cuando = fecha(trabajo.get("inicio")).atZoneSameInstant(ZoneId.of("America/Guayaquil"))
                .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
        notificaciones.crearGenerica(destinatario,Notificacion.TipoNotificacion.CALENDARIO,
                "Tu clase virtual \"" + trabajo.get("titulo") + "\" comienza el " + cuando + ". Consulta Aulas Virtuales.");
        repository.enviado(id);
    }

    private OffsetDateTime fecha(Object valor) {
        if (valor instanceof OffsetDateTime fecha) return fecha;
        if (valor instanceof java.sql.Timestamp fecha) return fecha.toInstant().atOffset(java.time.ZoneOffset.UTC);
        throw new IllegalStateException("Fecha de trabajo inválida");
    }
}
