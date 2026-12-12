package ec.edu.bellini.sagab.modules.payments.service;

import ec.edu.bellini.sagab.modules.payments.dto.PaymentAutomationDtos.*;
import ec.edu.bellini.sagab.modules.payments.dto.request.PaymentAutomationRequests.*;
import ec.edu.bellini.sagab.modules.payments.dto.response.PaymentAutomationResponses.*;
import ec.edu.bellini.sagab.modules.payments.repository.PaymentAutomationRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.*;

@Service
public class PaymentAutomationService {
    private final PaymentAutomationRepository repository;
    private final BankCsvParser parser;
    private final PensionCharges charges;
    private final FinanzasService finances;
    private final ReceiptOcrProvider ocr;
    public PaymentAutomationService(PaymentAutomationRepository repository,BankCsvParser parser,
            PensionCharges charges,FinanzasService finances,ReceiptOcrProvider ocr) {
        this.repository=repository;this.parser=parser;this.charges=charges;this.finances=finances;this.ocr=ocr;
    }
    private long actor(Authentication auth) {
        if(auth==null || !auth.isAuthenticated() || auth.getAuthorities().stream().noneMatch(a->
                a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_SUPER_ADMIN")))
            throw new AccessDeniedException("Operación financiera no autorizada.");
        return repository.actor(auth.getName());
    }
    @Transactional(readOnly=true)
    public List<Policy> policies(Authentication auth) { actor(auth);return repository.policies(); }
    @Transactional
    public Policy savePolicy(PolicyRequest request,Authentication auth) {
        long user=actor(auth);
        PensionCharges.validateMonth(request.mesInicio()); PensionCharges.validateMonth(request.mesFin());
        if(request.mesFin().isBefore(request.mesInicio()) || !repository.validPolicyContext(request))
            throw new IllegalArgumentException("La política debe usar un rubro de pensión y meses del período seleccionado.");
        if(request.id()!=null) repository.policy(request.id(),true).orElseThrow(()->new NoSuchElementException("La política no existe."));
        return repository.savePolicy(request,user);
    }
    @Transactional(readOnly=true)
    public List<Benefit> benefits(long policy,Authentication auth) { actor(auth);return repository.benefits(policy); }
    @Transactional
    public void saveBenefit(BenefitRequest r,Authentication auth) {
        long user=actor(auth);
        PensionCharges.validateMonth(r.mesInicio()); PensionCharges.validateMonth(r.mesFin());
        Policy p=repository.policy(r.idPolitica(),true).orElseThrow(()->new NoSuchElementException("La política no existe."));
        if(!repository.studentInPolicy(r.idEstudiante(),p.id()) || r.mesInicio().isBefore(p.mesInicio())
                || r.mesFin().isAfter(p.mesFin()) || r.mesFin().isBefore(r.mesInicio())
                || (r.tipo().equals("PORCENTAJE") && r.valor().compareTo(new BigDecimal("100"))>0)
                || (r.tipo().equals("FIJO") && r.valor().compareTo(p.valorBase())>0))
            throw new IllegalArgumentException("El beneficio no corresponde al estudiante, importe o vigencia de la política.");
        repository.saveBenefit(r,user);
    }
    @Transactional
    public Generation generate(GenerateRequest r,Authentication auth) {
        actor(auth);return new Generation(charges.generate(r.idPolitica(),r.mes(),null).size(),r.mes());
    }
    @Transactional
    public ImportResult importCsv(String alias,MultipartFile file,Authentication auth) {
        long user=actor(auth);
        if(alias==null || !alias.matches("[A-Za-z0-9_-]{2,60}")) throw new IllegalArgumentException("Use un alias de cuenta entre 2 y 60 caracteres, sin datos bancarios personales.");
        if(file==null || file.isEmpty() || file.getSize()>BankCsvParser.MAX_BYTES
                || file.getOriginalFilename()==null || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".csv"))
            throw new IllegalArgumentException("Adjunte un CSV de hasta 2 MB.");
        byte[] bytes;
        try { bytes=file.getBytes(); } catch(java.io.IOException e) { throw new IllegalArgumentException("No se pudo leer el CSV."); }
        List<BankRow> rows=parser.parse(bytes);
        String hash;
        try { hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch(java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        repository.lockImport(alias);
        long batch=repository.importBatch(alias,hash,user);
        int created=0;
        for(BankRow row:rows) if(repository.addMovement(batch,alias,row)) created++;
        return new ImportResult(batch,created,rows.size()-created);
    }
    @Transactional(readOnly=true)
    public List<Movement> movements(Authentication auth) {
        actor(auth);
        List<Movement> movements=repository.movements();
        Map<Long,List<Suggestion>> suggestions=repository.suggestions(movements.stream().map(Movement::id).toList());
        return movements.stream().map(m->new Movement(m.id(),m.aliasCuenta(),m.identificador(),m.fecha(),m.valor(),
            m.moneda(),m.referencia(),m.codigoEstudiante(),m.estado(),m.idPago(),m.idObligacion(),
            suggestions.getOrDefault(m.id(),List.of()))).toList();
    }
    @Transactional
    public Movement review(long id,ReviewRequest r,Authentication auth) {
        long user=actor(auth);
        Movement m=repository.movement(id,true).orElseThrow(()->new NoSuchElementException("El movimiento no existe."));
        String desired=r.confirmar()?"VALIDADO":"RECHAZADO";
        if(m.estado().equals(desired)) return m;
        if(!m.estado().equals("EN_REVISION")) throw new IllegalArgumentException("El movimiento ya tiene una decisión distinta.");
        repository.review(id,desired,user,r.observaciones());
        return repository.movement(id,false).orElseThrow();
    }
    @Transactional
    public Reconciliation reconcile(long id,ReconcileRequest r,Authentication auth) {
        actor(auth);
        Movement m=repository.movement(id,true).orElseThrow(()->new NoSuchElementException("El movimiento no existe."));
        if(m.estado().equals("CONCILIADO")) {
            if(!Objects.equals(m.idObligacion(),r.idObligacion()) || (r.idPago()!=null && !Objects.equals(m.idPago(),r.idPago())))
                throw new IllegalArgumentException("El movimiento ya se aplicó a otra operación.");
            return new Reconciliation(id,m.idPago(),m.idObligacion(),m.estado());
        }
        if(!m.estado().equals("VALIDADO")) throw new IllegalArgumentException("Primero confirme el movimiento con evidencia bancaria independiente del comprobante.");
        Long payment=finances.confirmarMovimientoBancario(id,r.idObligacion(),r.idPago(),m.valor(),m.fecha(),m.referencia(),auth);
        repository.reconciled(id);
        return new Reconciliation(id,payment,r.idObligacion(),"CONCILIADO");
    }
    @Transactional(readOnly=true)
    public Summary summary(LocalDate from,LocalDate until,Authentication auth) {
        actor(auth);
        if(from==null || until==null || until.isBefore(from) || until.isAfter(from.plusYears(5))) throw new IllegalArgumentException("Intervalo de reporte inválido (máximo cinco años).");
        return repository.summary(from,until);
    }
    @Transactional(readOnly=true)
    public Analytics analytics(LocalDate from,LocalDate until,Authentication auth) {
        actor(auth);
        if(from==null || until==null || until.isBefore(from) || until.isAfter(from.plusYears(5)))throw new IllegalArgumentException("Intervalo de reporte inválido (máximo cinco años)");
        return repository.analytics(from,until);
    }
    @Transactional(readOnly=true)
    public PreferencesResponse preferences(Authentication auth) { actor(auth);return repository.preferences(); }
    @Transactional
    public PreferencesResponse preferences(PreferencesRequest p,Authentication auth) { actor(auth);repository.preferences(p);return new PreferencesResponse(p.estudiante(), p.representante(), p.admin(), p.superAdmin()); }
    @Transactional(readOnly=true)
    public Capabilities capabilities(Authentication auth) {
        actor(auth);return new Capabilities(ocr.configurado(),false,"El OCR produce sugerencias. La importación CSV requiere validación administrativa; OCR nunca confirma pagos. No hay conexión bancaria automática configurada.");
    }
    @Transactional(readOnly=true)
    public List<Policy> automaticPolicies() { return repository.policies().stream().filter(Policy::automatica).toList(); }
    @Transactional
    public void runAutomatic(long policy) {
        runAutomatic(policy,LocalDate.now(java.time.ZoneId.of("America/Guayaquil")).withDayOfMonth(1));
    }
    @Transactional
    public void runAutomatic(long policy,LocalDate month) {
        Policy p=repository.policy(policy,true).orElseThrow();
        if(!p.automatica() || month.isBefore(p.mesInicio()) || month.isAfter(p.mesFin())) return;
        charges.generate(policy,month,null);
    }
    @Transactional
    public void reminders() {
        for(long id:repository.reminders(false)) repository.notifyFamily("OBLIGACION:"+id+":PREVIO",id,"Su obligación de pensión está próxima a vencer. Consulte su saldo pendiente.");
        for(long id:repository.reminders(true)) repository.notifyFamily("OBLIGACION:"+id+":MORA",id,"Tiene una obligación de pensión vencida. Consulte su saldo y contacte a administración si necesita ayuda.");
    }
}
