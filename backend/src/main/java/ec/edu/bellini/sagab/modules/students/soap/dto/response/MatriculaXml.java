package ec.edu.bellini.sagab.modules.students.soap.dto.response;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;

/** Matrícula creada, tal como se devuelve en la respuesta SOAP. */
@XmlAccessorType(XmlAccessType.FIELD)
public class MatriculaXml {
    public Long idEstudiante;
    public String codigo;
    public String usuarioEstudiante;
    public String canalActivacion;
    public String enlaceActivacion;
}
