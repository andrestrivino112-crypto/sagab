package ec.edu.bellini.sagab.modules.students.soap.dto.request;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlRootElement;

/** Cuerpo SOAP {@code consultarMatriculaRequest}. */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlRootElement(name = "consultarMatriculaRequest")
public class ConsultarMatriculaXml {
    private String codigo;

    public String getCodigo() {
        return codigo;
    }
}
