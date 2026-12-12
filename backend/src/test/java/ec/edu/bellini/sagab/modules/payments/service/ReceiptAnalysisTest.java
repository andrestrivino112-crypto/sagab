package ec.edu.bellini.sagab.modules.payments.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import ec.edu.bellini.sagab.modules.payments.dto.response.ReceiptAnalysisResponses.Analysis;
import ec.edu.bellini.sagab.modules.payments.repository.ReceiptAnalysisRepository;
import ec.edu.bellini.sagab.modules.storage.service.StorageService;
import ec.edu.bellini.sagab.modules.students.service.EstudianteService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReceiptAnalysisTest {
    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());
    @Test void proveedorDeshabilitadoNoExigeSecretosNiEnviaDocumentos() {
        var provider = new HttpReceiptOcrProvider(false,"","",json);
        assertFalse(provider.configurado());
        assertThrows(IllegalStateException.class, () -> provider.extraer(new byte[]{1},"image/png"));
    }
    @Test void habilitarExigeHttpsYTokenYRechazaResultadosInvalidos() {
        assertThrows(IllegalStateException.class, () -> new HttpReceiptOcrProvider(true,"http://ejemplo.invalid","prueba",json));
        assertThrows(IllegalStateException.class, () -> new HttpReceiptOcrProvider(true,"https://ejemplo.invalid","",json));
        var provider = new HttpReceiptOcrProvider(false,"","",json);
        assertThrows(IllegalStateException.class, () -> provider.parsear("{\"importe\":10.123,\"confianza\":0.9}".getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalStateException.class, () -> provider.parsear("{\"importe\":10,\"confianza\":2}".getBytes(StandardCharsets.UTF_8)));
        var hints = provider.parsear("{\"importe\":20,\"fecha\":\"2026-01-01\",\"referencia\":\"CI-123\",\"confianza\":0.9}".getBytes(StandardCharsets.UTF_8));
        assertEquals(new BigDecimal("20"), hints.importe());
    }
    @Test void consultaCompruebaPropiedadAntesDeDevolverSugerencias() {
        var repo=mock(ReceiptAnalysisRepository.class); var provider=mock(ReceiptOcrProvider.class);
        var storage=mock(StorageService.class);var students=mock(EstudianteService.class);
        var service=new ReceiptAnalysisService(repo,provider,storage,students);
        var auth=UsernamePasswordAuthenticationToken.authenticated("ci",null,java.util.List.of());
        when(repo.consultar(1L,false)).thenReturn(Optional.of(new ReceiptAnalysisRepository.Work(
                new Analysis(1L,"ANALIZADO",1,new BigDecimal("20"),null,"CI",new BigDecimal("0.9"),null),7L,"privado","image/png")));
        when(students.esPropio(7L,auth)).thenReturn(false);
        assertThrows(AccessDeniedException.class,()->service.consultar(1L,auth));
        verifyNoInteractions(provider,storage);
    }
    @Test void analisisSoloPersisteSugerenciasSinDependenciasParaAprobarPagos() {
        var repo=mock(ReceiptAnalysisRepository.class); var provider=mock(ReceiptOcrProvider.class);
        var storage=mock(StorageService.class);var students=mock(EstudianteService.class);
        var service=new ReceiptAnalysisService(repo,provider,storage,students);
        var hints=new ReceiptOcrProvider.Hints(new BigDecimal("20"),null,"CI",new BigDecimal("0.9"));
        var bytes=new byte[]{1,2};when(provider.configurado()).thenReturn(true);
        when(repo.consultar(1L,true)).thenReturn(Optional.of(new ReceiptAnalysisRepository.Work(
                new Analysis(1L,"PENDIENTE",0,null,null,null,null,null),7L,"privado","image/png")));
        when(storage.leerPrivado("privado",8L*1024*1024)).thenReturn(bytes);
        when(provider.extraer(bytes,"image/png")).thenReturn(hints);
        service.analizar(1L);
        verify(repo).consultar(1L,true);verify(repo).resultado(1L,hints);verifyNoInteractions(students);
        verifyNoMoreInteractions(repo);
    }
}
