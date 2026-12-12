package ec.edu.bellini.sagab.modules.payments.service;

import ec.edu.bellini.sagab.modules.payments.dto.response.PaymentAutomationResponses.Policy;
import ec.edu.bellini.sagab.modules.payments.repository.PaymentAutomationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;

/** Contrato único de cargos: la generación masiva y el portal usan la misma tarifa/beneficio. */
@Service
public class PensionCharges {
    private final PaymentAutomationRepository repository;
    public PensionCharges(PaymentAutomationRepository repository) { this.repository=repository; }

    @Transactional
    public List<Long> generate(long idPolicy, LocalDate month, Long student) {
        Policy policy=repository.policy(idPolicy,true).orElseThrow(()->new NoSuchElementException("La política no existe."));
        validateMonth(month);
        if(month.isBefore(policy.mesInicio()) || month.isAfter(policy.mesFin()) || month.isAfter(LocalDate.now().withDayOfMonth(1))) {
            throw new IllegalArgumentException("El mes está fuera de la política o todavía no ha comenzado.");
        }
        List<Long> created=repository.generate(policy,month,student);
        for(Long id:created) repository.notifyFamily("OBLIGACION:"+id+":CREADA",id,"Se generó una obligación mensual. Consulte el importe y vencimiento en su estado de cuenta.");
        return created;
    }

    @Transactional
    public boolean generateForStudent(long student,int rubro,LocalDate month) {
        var policy=repository.policyForRubro(rubro);
        if(policy.isEmpty()) return false;
        generate(policy.get(),month,student);
        return true;
    }

    public static void validateMonth(LocalDate month) {
        if(month==null || month.getDayOfMonth()!=1) throw new IllegalArgumentException("El mes debe ser el primer día del mes.");
    }
}
