package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.academic.entity.Paralelo;
import ec.edu.bellini.sagab.modules.academic.repository.ParaleloRepository;
import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import ec.edu.bellini.sagab.modules.students.repository.CargaMasivaMatriculaRepository;
import ec.edu.bellini.sagab.modules.students.soap.endpoint.CargaMasivaSoapEndpoint;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class CargaMasivaMatriculaServiceTest {
    private final CargaMasivaMatriculaRepository repository = mock(CargaMasivaMatriculaRepository.class);
    private final ParaleloRepository paralelos = mock(ParaleloRepository.class);
    private final CargaMasivaMatriculaService service = new CargaMasivaMatriculaService(
            repository, paralelos, Validation.buildDefaultValidatorFactory().getValidator(), 2);

    @BeforeEach
    void paraleloExistente() {
        var paralelo = new Paralelo();
        ReflectionTestUtils.setField(paralelo, "id", 1);
        ReflectionTestUtils.setField(paralelo, "nivel", "1° BGU");
        ReflectionTestUtils.setField(paralelo, "seccion", "A");
        ReflectionTestUtils.setField(paralelo, "anioLectivo", "2025-2026");
        when(paralelos.findAll()).thenReturn(List.of(paralelo));
    }

    private static MatriculaRequest estudiante(String cedula) {
        return new MatriculaRequest("Alumno Uno", "Ficticio Prueba", cedula, LocalDate.of(2011, 1, 15), "M",
                "1° BGU", "A", "2025-2026", null, "Calle Ficticia 1", null, null, null, "Representante Demo",
                "Ficticio Prueba", "1700001017", "Madre", "representante@example.com", "0990000001",
                "Contacto Demo 0990000001", List.of("cedula_est", "partida", "foto", "conducta"));
    }

    @Test
    void insertaElLoteValido() {
        assertEquals(2, service.cargar(List.of(estudiante("1700000019"), estudiante("1700000027"))));
        verify(repository).insertar(anyList());
    }

    @Test
    void noInsertaNadaSiHayDuplicadosOCedulasRegistradas() {
        when(repository.cedulasRegistradas(anyList())).thenReturn(Set.of("1700000027"));
        var registrada = assertThrows(IllegalArgumentException.class,
                () -> service.cargar(List.of(estudiante("1700000019"), estudiante("1700000027"))));
        assertTrue(registrada.getMessage().startsWith("Estudiante 2: cédula ya registrada"));
        assertThrows(IllegalArgumentException.class,
                () -> service.cargar(List.of(estudiante("1700000019"), estudiante("1700000019"))));
        verify(repository, never()).insertar(any());
    }

    @Test
    void respetaElMaximoConfigurado() {
        var fila = estudiante("1700000019");
        assertThrows(IllegalArgumentException.class, () -> service.cargar(List.of(fila, fila, fila)));
        verifyNoInteractions(repository);
    }

    @Test
    void laOperacionSoapEstaDeshabilitadaPorDefectoYEsSoloDeSecretaria() {
        var condicion = CargaMasivaSoapEndpoint.class.getAnnotation(ConditionalOnProperty.class);
        assertEquals("true", condicion.havingValue());
        assertFalse(condicion.matchIfMissing());
        assertEquals("hasAnyRole('ADMIN','SUPER_ADMIN')",
                CargaMasivaSoapEndpoint.class.getAnnotation(PreAuthorize.class).value());
    }
}
