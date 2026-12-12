package ec.edu.bellini.sagab.modules.payments.service;

import ec.edu.bellini.sagab.modules.payments.entity.Pago;

import ec.edu.bellini.sagab.modules.payments.repository.PaymentAutomationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Contrato público para bitácora y avisos financieros transaccionales en la aplicación. */
@Service
public class PaymentEvents {
    private final PaymentAutomationRepository repository;
    public PaymentEvents(PaymentAutomationRepository repository) { this.repository=repository; }

    @Transactional
    public void transition(Long idPago, String previous, String next, Long actor) {
        repository.transition(idPago,previous,next,actor);
    }

    @Transactional
    public void notifyPayment(Long idPago, Long idObligacion, String event) {
        String message = switch(event) {
            case "RECIBIDO" -> "Comprobante recibido. El pago está en revisión y todavía no confirma recepción de dinero.";
            case "RECHAZADO" -> "El comprobante fue rechazado. Consulte su estado de cuenta o contacte a administración.";
            default -> "Pago confirmado. Su saldo se actualizó en el estado de cuenta.";
        };
        repository.notifyFamily("PAGO:"+idPago+":"+event,idObligacion,message);
        if ("RECIBIDO".equals(event)) repository.notifyAdmins("PAGO:"+idPago+":REVISION", "Hay un comprobante de pago pendiente de revisión administrativa.");
    }
}
