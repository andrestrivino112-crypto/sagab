package ec.edu.bellini.sagab.modules.students.soap.dto.request;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;

import java.util.ArrayList;
import java.util.List;

/** Un estudiante del mensaje SOAP. Solo transporta datos; la fecha llega como texto ISO. */
@XmlAccessorType(XmlAccessType.FIELD)
public class EstudianteXml {
    public String estudianteNombres;
    public String estudianteApellidos;
    public String estudianteCedula;
    public String fechaNacimiento;
    public String genero;
    public String nivel;
    public String seccion;
    public String anioLectivo;
    public String institucionProcedencia;
    public String direccion;
    public String telefonoEstudiante;
    public String tipoSangre;
    public String condicionMedica;
    public String representanteNombres;
    public String representanteApellidos;
    public String representanteCedula;
    public String parentesco;
    public String representanteEmail;
    public String representanteTelefono;
    public String contactoEmergencia;

    @XmlElement(name = "documento")
    public List<String> documentos = new ArrayList<>();
}
