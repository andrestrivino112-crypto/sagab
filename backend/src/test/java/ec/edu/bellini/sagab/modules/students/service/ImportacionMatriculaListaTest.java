package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ImportacionMatriculaListaTest {
    private final MatriculaService matriculas = mock(MatriculaService.class);
    private final ImportacionMatriculas service = new ImportacionMatriculaService(
            new MatriculaCsvParser(), matriculas, Validation.buildDefaultValidatorFactory().getValidator());

    @Test
    void rechazaListaVaciaOMayorQueElLimite() {
        MatriculaRequest fila = null;
        assertThrows(IllegalArgumentException.class, () -> service.importar(List.of()));
        assertThrows(IllegalArgumentException.class, () -> service.importar(Collections.nCopies(101, fila)));
        verifyNoInteractions(matriculas);
    }
}
