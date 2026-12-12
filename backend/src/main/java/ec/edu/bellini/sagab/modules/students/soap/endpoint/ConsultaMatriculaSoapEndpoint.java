package ec.edu.bellini.sagab.modules.students.soap.endpoint;

import ec.edu.bellini.sagab.modules.students.service.GestionMatriculas;
import ec.edu.bellini.sagab.modules.students.soap.dto.request.ConsultarMatriculaXml;
import ec.edu.bellini.sagab.modules.students.soap.dto.response.ConsultarMatriculaResultadoXml;
import ec.edu.bellini.sagab.modules.students.soap.mapper.MatriculaSoapMapper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

/** Consulta SOAP: el mismo servicio que usa la pantalla principal. */
@Endpoint
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
public class ConsultaMatriculaSoapEndpoint {
    private final GestionMatriculas gestion;
    private final MatriculaSoapMapper mapper;

    public ConsultaMatriculaSoapEndpoint(GestionMatriculas gestion, MatriculaSoapMapper mapper) {
        this.gestion = gestion;
        this.mapper = mapper;
    }

    @PayloadRoot(namespace = MatriculaSoapEndpoint.NAMESPACE, localPart = "consultarMatriculaRequest")
    @ResponsePayload
    public ConsultarMatriculaResultadoXml consultar(@RequestPayload ConsultarMatriculaXml solicitud) {
        return mapper.aRespuesta(gestion.porCodigo(solicitud.getCodigo()));
    }
}
