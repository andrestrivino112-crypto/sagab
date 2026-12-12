package ec.edu.bellini.sagab.modules.students.soap.dto.response;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlRootElement;

/** Resumen de la carga; no devuelve las fichas para no inflar la respuesta. */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlRootElement(name = "cargarMatriculasMasivasResponse")
public class CargaMasivaResultadoXml {
    public int total;
    /** Tiempo de validación e inserción; no incluye la lectura del XML ni el commit. */
    public long milisegundos;
}
