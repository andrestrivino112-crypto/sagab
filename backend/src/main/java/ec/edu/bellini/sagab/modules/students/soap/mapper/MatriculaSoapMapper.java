package ec.edu.bellini.sagab.modules.students.soap.mapper;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses.ImportacionResponse;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses.MatriculaResponse;
import ec.edu.bellini.sagab.modules.students.dto.response.ConsultaMatriculaResponse;
import ec.edu.bellini.sagab.modules.students.soap.dto.request.EstudianteXml;
import ec.edu.bellini.sagab.modules.students.soap.dto.response.ConsultarMatriculaResultadoXml;
import ec.edu.bellini.sagab.modules.students.soap.dto.response.ImportarMatriculasResultadoXml;
import ec.edu.bellini.sagab.modules.students.soap.dto.response.MatriculaXml;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** Traduce entre los mensajes XML y los contratos del dominio de matrícula. */
@Component
public class MatriculaSoapMapper {

    public MatriculaRequest aSolicitud(EstudianteXml x) {
        return new MatriculaRequest(
                limpio(x.estudianteNombres), limpio(x.estudianteApellidos), limpio(x.estudianteCedula),
                fecha(x.fechaNacimiento), limpio(x.genero), limpio(x.nivel), limpio(x.seccion),
                limpio(x.anioLectivo), opcional(x.institucionProcedencia), limpio(x.direccion),
                opcional(x.telefonoEstudiante), opcional(x.tipoSangre), opcional(x.condicionMedica),
                limpio(x.representanteNombres), limpio(x.representanteApellidos),
                limpio(x.representanteCedula), limpio(x.parentesco), limpio(x.representanteEmail),
                limpio(x.representanteTelefono), limpio(x.contactoEmergencia),
                x.documentos.stream().map(MatriculaSoapMapper::limpio).toList());
    }

    public ImportarMatriculasResultadoXml aRespuesta(ImportacionResponse resultado) {
        var xml = new ImportarMatriculasResultadoXml();
        xml.total = resultado.total();
        xml.matriculas = resultado.matriculas().stream().map(this::aXml).toList();
        return xml;
    }

    public ConsultarMatriculaResultadoXml aRespuesta(ConsultaMatriculaResponse m) {
        var xml = new ConsultarMatriculaResultadoXml();
        xml.codigo = m.codigo();
        xml.nombres = m.nombres();
        xml.apellidos = m.apellidos();
        xml.nivel = m.nivel();
        xml.seccion = m.seccion();
        xml.anioLectivo = m.anioLectivo();
        xml.activo = m.activo();
        xml.origen = m.origen();
        return xml;
    }

    private MatriculaXml aXml(MatriculaResponse m) {
        var xml = new MatriculaXml();
        xml.idEstudiante = m.idEstudiante();
        xml.codigo = m.codigo();
        xml.usuarioEstudiante = m.usuarioEstudiante();
        xml.canalActivacion = m.canalActivacion();
        xml.enlaceActivacion = m.enlaceActivacion();
        return xml;
    }

    /** xs:date admite zona horaria, que aquí no aplica: se exige AAAA-MM-DD. */
    private static LocalDate fecha(String valor) {
        try {
            return LocalDate.parse(limpio(valor));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("fechaNacimiento debe tener el formato AAAA-MM-DD.");
        }
    }

    private static String limpio(String valor) {
        return valor == null ? "" : valor.trim();
    }

    private static String opcional(String valor) {
        String texto = limpio(valor);
        return texto.isEmpty() ? null : texto;
    }
}
