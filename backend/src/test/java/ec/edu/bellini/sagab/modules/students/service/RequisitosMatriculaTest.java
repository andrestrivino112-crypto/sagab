package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.repository.ConsultaMatriculaMapper;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.identity.service.AccesoMatriculaService;
import ec.edu.bellini.sagab.shared.exception.ReglaNegocioException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RequisitosMatriculaTest {
    private final EstudianteRepository estudiantes = mock(EstudianteRepository.class);
    private final GestionMatriculas gestion = new GestionMatriculaService(
            estudiantes, mock(ConsultaMatriculaMapper.class), mock(AccesoMatriculaService.class));

    @Test
    void laEdadPermitidaVaDeTresAVeinteAnios() {
        assertTrue(ReglasMatricula.edadPermitida(LocalDate.now().minusYears(3)));
        assertTrue(ReglasMatricula.edadPermitida(LocalDate.now().minusYears(20)));
        assertFalse(ReglasMatricula.edadPermitida(LocalDate.now().minusYears(2)));
        assertFalse(ReglasMatricula.edadPermitida(LocalDate.now().minusYears(21)));
        assertFalse(ReglasMatricula.edadPermitida(null));
    }

    @Test
    void consultarPorCodigoRechazaFormatoInvalidoSinTocarLaBase() {
        var error = assertThrows(ReglaNegocioException.class, () -> gestion.porCodigo("' OR 1=1"));
        assertEquals("codigo", error.campo());
        verify(estudiantes, never()).findByCodigo(any());
    }

    @Test
    void consultarUnCodigoInexistenteNoDevuelveDatos() {
        when(estudiantes.findByCodigo("EST-9999")).thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () -> gestion.porCodigo(" est-9999 "));
    }
}
