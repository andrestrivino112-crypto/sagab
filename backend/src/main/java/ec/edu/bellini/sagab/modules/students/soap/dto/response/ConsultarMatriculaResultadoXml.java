package ec.edu.bellini.sagab.modules.students.soap.dto.response;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;

/** Cuerpo SOAP {@code consultarMatriculaResponse}; el orden es el del XSD. */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(propOrder = {"codigo", "nombres", "apellidos", "nivel", "seccion", "anioLectivo", "activo", "origen"})
@XmlRootElement(name = "consultarMatriculaResponse")
public class ConsultarMatriculaResultadoXml {
    public String codigo;
    public String nombres;
    public String apellidos;
    public String nivel;
    public String seccion;
    public String anioLectivo;
    public boolean activo;
    public String origen;
}
