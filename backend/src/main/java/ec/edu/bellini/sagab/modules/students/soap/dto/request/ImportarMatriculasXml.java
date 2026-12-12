package ec.edu.bellini.sagab.modules.students.soap.dto.request;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

import java.util.ArrayList;
import java.util.List;

/** Cuerpo SOAP {@code importarMatriculasRequest}; espejo de soap/matriculas.xsd. */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlRootElement(name = "importarMatriculasRequest")
public class ImportarMatriculasXml {
    @XmlElement(name = "estudiante")
    private List<EstudianteXml> estudiantes = new ArrayList<>();

    public List<EstudianteXml> getEstudiantes() {
        return estudiantes;
    }
}
