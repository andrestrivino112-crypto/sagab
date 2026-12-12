package ec.edu.bellini.sagab.modules.payments.service;

import ec.edu.bellini.sagab.modules.payments.repository.ReceiptAnalysisRepository;
import ec.edu.bellini.sagab.modules.payments.dto.response.ReceiptAnalysisResponses.Analysis;
import ec.edu.bellini.sagab.modules.storage.service.StorageService;
import ec.edu.bellini.sagab.modules.students.service.EstudianteService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.NoSuchElementException;

@Service
public class ReceiptAnalysisService {
    private final ReceiptAnalysisRepository repository;
    private final ReceiptOcrProvider provider;
    private final StorageService storage;
    private final EstudianteService estudiantes;
    public ReceiptAnalysisService(ReceiptAnalysisRepository repository,ReceiptOcrProvider provider,StorageService storage,EstudianteService estudiantes) {
        this.repository=repository;this.provider=provider;this.storage=storage;this.estudiantes=estudiantes;
    }
    @Transactional public void encolar(Long idPago) { repository.encolar(idPago,provider.configurado()); }
    @Transactional public void analizar(Long idPago) {
        if(!provider.configurado())return;
        var trabajo=repository.consultar(idPago,true);
        if(trabajo.isEmpty())return;
        var actual=trabajo.get();
        if(!java.util.List.of("PENDIENTE","ERROR").contains(actual.analysis().estado()) || actual.analysis().intentos()>=5)return;
        repository.resultado(idPago,provider.extraer(storage.leerPrivado(actual.clave(),8L*1024*1024),actual.mime()));
        // Nunca llama aprobar/conciliar ni modifica pago u obligación.
    }
    @Transactional public void fallo(Long idPago) { repository.fallo(idPago); }
    @Transactional(readOnly=true) public Analysis consultar(Long idPago,Authentication auth) {
        var trabajo=repository.consultar(idPago,false).orElseThrow(()->new NoSuchElementException("No hay análisis para este comprobante"));
        if(!estudiantes.esPropio(trabajo.idEstudiante(),auth))throw new AccessDeniedException("Acceso denegado");
        return trabajo.analysis();
    }
    @Transactional public void reintentar(Long idPago,Authentication auth) {
        if(auth.getAuthorities().stream().noneMatch(a->java.util.Set.of("ROLE_ADMIN","ROLE_SUPER_ADMIN").contains(a.getAuthority())))throw new AccessDeniedException("Acceso denegado");
        if(!provider.configurado())throw new IllegalArgumentException("Configure el proveedor OCR antes de solicitar el análisis");
        repository.consultar(idPago,true).orElseThrow(()->new NoSuchElementException("No hay comprobante analizable"));repository.reintentar(idPago);
    }
}
