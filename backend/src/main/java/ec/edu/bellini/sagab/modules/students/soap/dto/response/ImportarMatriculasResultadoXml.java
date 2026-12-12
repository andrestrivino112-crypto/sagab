package ec.edu.bellini.sagab.modules.students.soap.dto.response;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

import java.util.ArrayList;
import java.util.List;

/** Cuerpo SOAP {@code importarMatriculasResponse}. */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlRootElement(name = "importarMatriculasResponse")
public class ImportarMatriculasResultadoXml {
    public int total;

    @XmlElement(name = "matricula")
    public List<MatriculaXml> matriculas = new ArrayList<>();
}
