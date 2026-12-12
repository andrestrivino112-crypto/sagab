package ec.edu.bellini.sagab.modules.payments.service;

import ec.edu.bellini.sagab.modules.payments.repository.PaymentJobsRepository;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.springframework.security.access.AccessDeniedException;

class PaymentJobsTest {
    @Test void reintentaElMesOriginalYConfirmaSoloSiElNegocioTermina() {
        var repo=mock(PaymentJobsRepository.class);var automation=mock(PaymentAutomationService.class);
        var service=new PaymentJobsService(repo,automation);String key="PENSION:1:2026-09";
        when(repo.bloquear(key)).thenReturn(Optional.of(new PaymentJobsRepository.Work(key,"PENSION",1L)));
        service.ejecutar(key);
        verify(automation).runAutomatic(1L,LocalDate.of(2026,9,1));verify(repo).resuelto(key);
    }
    @Test void falloNoMarcaResueltoYUnTrabajoTomadoPorOtraInstanciaNoSeEjecuta() {
        var repo=mock(PaymentJobsRepository.class);var automation=mock(PaymentAutomationService.class);
        var service=new PaymentJobsService(repo,automation);String key="AVISOS:CI";
        when(repo.bloquear(key)).thenReturn(Optional.empty());service.ejecutar(key);verifyNoInteractions(automation);
        when(repo.bloquear(key)).thenReturn(Optional.of(new PaymentJobsRepository.Work(key,"AVISOS",null)));
        doThrow(new IllegalStateException()).when(automation).reminders();
        assertThrows(IllegalStateException.class,()->service.ejecutar(key));verify(repo,never()).resuelto(key);
    }
    @Test void recuperacionOperativaExigeAdministracion() {
        var repo=mock(PaymentJobsRepository.class);var service=new PaymentJobsService(repo,mock(PaymentAutomationService.class));
        assertThrows(AccessDeniedException.class,()->service.estados(null));
        assertThrows(AccessDeniedException.class,()->service.reintentar("CI",null));verifyNoInteractions(repo);
    }
}
