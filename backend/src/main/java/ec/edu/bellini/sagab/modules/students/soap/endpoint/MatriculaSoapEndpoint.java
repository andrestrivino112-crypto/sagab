package ec.edu.bellini.sagab.modules.students.soap.endpoint;

import ec.edu.bellini.sagab.modules.students.service.ImportacionMatriculas;
import ec.edu.bellini.sagab.modules.students.soap.dto.request.ImportarMatriculasXml;
import ec.edu.bellini.sagab.modules.students.soap.dto.response.ImportarMatriculasResultadoXml;
import ec.edu.bellini.sagab.modules.students.soap.mapper.MatriculaSoapMapper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

/** Capa de presentación SOAP: autoriza, traduce y delega. No contiene reglas de matrícula. */
@Endpoint
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
public class MatriculaSoapEndpoint {
    public static final String NAMESPACE = "http://bellini.edu.ec/sagab/matriculas";

    private final ImportacionMatriculas importaciones;
    private final MatriculaSoapMapper mapper;

    public MatriculaSoapEndpoint(ImportacionMatriculas importaciones, MatriculaSoapMapper mapper) {
        this.importaciones = importaciones;
        this.mapper = mapper;
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "importarMatriculasRequest")
    @ResponsePayload
    public ImportarMatriculasResultadoXml importar(@RequestPayload ImportarMatriculasXml solicitud) {
        var filas = solicitud.getEstudiantes().stream().map(mapper::aSolicitud).toList();
        return mapper.aRespuesta(importaciones.importar(filas));
    }
}
