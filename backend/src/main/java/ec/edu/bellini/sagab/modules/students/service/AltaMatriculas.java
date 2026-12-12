package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses.MatriculaResponse;
import ec.edu.bellini.sagab.modules.students.entity.OrigenMatricula;

/** Crear una matrícula. Lo usan la pantalla (REST), el CSV y el sistema externo (SOAP). */
public interface AltaMatriculas {
    MatriculaResponse crear(MatriculaRequest solicitud, OrigenMatricula origen);
}
