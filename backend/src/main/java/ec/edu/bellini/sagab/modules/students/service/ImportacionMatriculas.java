package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses.ImportacionResponse;

import java.util.List;

/** Matrícula en lote, independiente del formato de entrada. Es todo o nada. */
public interface ImportacionMatriculas {
    ImportacionResponse importar(List<MatriculaRequest> estudiantes);
}
