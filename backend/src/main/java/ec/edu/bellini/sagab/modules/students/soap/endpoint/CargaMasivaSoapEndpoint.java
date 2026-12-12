package ec.edu.bellini.sagab.modules.students.soap.endpoint;

import ec.edu.bellini.sagab.modules.students.service.CargaMasivaMatriculas;
import ec.edu.bellini.sagab.modules.students.soap.dto.request.CargaMasivaXml;
import ec.edu.bellini.sagab.modules.students.soap.dto.response.CargaMasivaResultadoXml;
import ec.edu.bellini.sagab.modules.students.soap.mapper.MatriculaSoapMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

/** Operación de pruebas de capacidad. No existe salvo que se habilite expresamente. */
@Endpoint
@ConditionalOnProperty(name = "sagab.soap.carga-masiva.habilitada", havingValue = "true")
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
public class CargaMasivaSoapEndpoint {
    private final CargaMasivaMatriculas cargas;
    private final MatriculaSoapMapper mapper;

    public CargaMasivaSoapEndpoint(CargaMasivaMatriculas cargas, MatriculaSoapMapper mapper) {
        this.cargas = cargas;
        this.mapper = mapper;
    }

    @PayloadRoot(namespace = MatriculaSoapEndpoint.NAMESPACE, localPart = "cargarMatriculasMasivasRequest")
    @ResponsePayload
    public CargaMasivaResultadoXml cargar(@RequestPayload CargaMasivaXml solicitud) {
        long inicio = System.nanoTime();
        var respuesta = new CargaMasivaResultadoXml();
        respuesta.total = cargas.cargar(solicitud.getEstudiantes().stream().map(mapper::aSolicitud).toList());
        respuesta.milisegundos = (System.nanoTime() - inicio) / 1_000_000;
        return respuesta;
    }
}
