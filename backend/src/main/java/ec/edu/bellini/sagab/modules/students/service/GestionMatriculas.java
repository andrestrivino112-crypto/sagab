package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.ActualizarMatriculaRequest;
import ec.edu.bellini.sagab.modules.students.dto.request.ConsultaMatriculasRequest;
import ec.edu.bellini.sagab.modules.students.dto.response.ConsultaMatriculaResponse;
import ec.edu.bellini.sagab.modules.students.dto.response.EstudianteResponses.EstudianteMatriculado;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResumenResponse;
import ec.edu.bellini.sagab.shared.dto.response.PaginaResponse;

/** Listar, buscar, editar y retirar matrículas. */
public interface GestionMatriculas {
    PaginaResponse<MatriculaResumenResponse> listar(ConsultaMatriculasRequest consulta);

    EstudianteMatriculado ficha(long id);

    ConsultaMatriculaResponse porCodigo(String codigo);

    EstudianteMatriculado actualizar(long id, ActualizarMatriculaRequest datos);

    void retirar(long id);
}
