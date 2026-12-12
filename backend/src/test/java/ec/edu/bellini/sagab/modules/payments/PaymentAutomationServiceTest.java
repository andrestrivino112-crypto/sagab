package ec.edu.bellini.sagab.modules.payments;

import ec.edu.bellini.sagab.modules.payments.dto.request.PaymentAutomationRequests.*;
import ec.edu.bellini.sagab.modules.payments.dto.response.PaymentAutomationResponses.*;
import ec.edu.bellini.sagab.modules.payments.repository.PaymentAutomationRepository;
import ec.edu.bellini.sagab.modules.payments.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentAutomationServiceTest {
    private Authentication auth(String role) { return new UsernamePasswordAuthenticationToken("ci@example.invalid","",List.of(new SimpleGrantedAuthority("ROLE_"+role))); }
    private Movement movimiento(String estado) { return new Movement(1,"colegio","bank-1",LocalDate.of(2026,1,1),new BigDecimal("40.00"),"USD","ref-1","EST-CI",estado,"CONCILIADO".equals(estado)?8L:null,"CONCILIADO".equals(estado)?3L:null,List.of()); }
    @Test void estudianteNoImportaNiConsultaFinanzasInstitucionales() {
        var repo=mock(PaymentAutomationRepository.class); var fin=mock(FinanzasService.class);
        var svc=new PaymentAutomationService(repo,new BankCsvParser(),mock(PensionCharges.class),fin,mock(ReceiptOcrProvider.class));
        assertThrows(AccessDeniedException.class,()->svc.movements(auth("ESTUDIANTE")));
        assertThrows(AccessDeniedException.class,()->svc.importCsv("colegio",null,auth("REPRESENTANTE")));
        verifyNoInteractions(repo,fin);
    }
    @Test void importarNoEsConfirmarYMovimientoEnRevisionNoPuedeAplicarse() {
        var repo=mock(PaymentAutomationRepository.class); var fin=mock(FinanzasService.class);
        var svc=new PaymentAutomationService(repo,new BankCsvParser(),mock(PensionCharges.class),fin,mock(ReceiptOcrProvider.class));
        when(repo.movement(1,true)).thenReturn(Optional.of(movimiento("EN_REVISION")));
        assertThrows(IllegalArgumentException.class,()->svc.reconcile(1,new ReconcileRequest(3L,null),auth("ADMIN")));
        verifyNoInteractions(fin);
    }
    @Test void conciliacionRepetidaNoRegistraOtroPagoYNoAdmiteCambiarSuDestino() {
        var repo=mock(PaymentAutomationRepository.class); var fin=mock(FinanzasService.class);
        var svc=new PaymentAutomationService(repo,new BankCsvParser(),mock(PensionCharges.class),fin,mock(ReceiptOcrProvider.class));
        when(repo.movement(1,true)).thenReturn(Optional.of(movimiento("CONCILIADO")));
        assertEquals(8,svc.reconcile(1,new ReconcileRequest(3L,null),auth("SUPER_ADMIN")).idPago());
        assertThrows(IllegalArgumentException.class,()->svc.reconcile(1,new ReconcileRequest(4L,null),auth("ADMIN")));
        verifyNoInteractions(fin);
    }
    @Test void soloElValorPersistidoValidadoSeUsaParaRegistrarElPago() {
        var repo=mock(PaymentAutomationRepository.class); var fin=mock(FinanzasService.class);
        var svc=new PaymentAutomationService(repo,new BankCsvParser(),mock(PensionCharges.class),fin,mock(ReceiptOcrProvider.class));
        var admin=auth("ADMIN");
        when(repo.movement(1,true)).thenReturn(Optional.of(movimiento("VALIDADO")));
        when(fin.confirmarMovimientoBancario(1L,3L,null,new BigDecimal("40.00"),LocalDate.of(2026,1,1),"ref-1",admin)).thenReturn(8L);
        assertEquals(8,svc.reconcile(1,new ReconcileRequest(3L,null),admin).idPago());
        verify(repo).reconciled(1);
    }
}
