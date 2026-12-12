package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses.ImportacionResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** Matrícula en lote. Es todo o nada. */
public interface ImportacionMatriculas {
    /** Lote recibido del sistema externo. */
    ImportacionResponse importar(List<MatriculaRequest> estudiantes);

    /** Archivo CSV subido desde la pantalla. */
    ImportacionResponse importar(MultipartFile archivo);
}
