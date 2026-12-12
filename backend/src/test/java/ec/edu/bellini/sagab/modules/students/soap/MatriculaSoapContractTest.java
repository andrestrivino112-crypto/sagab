package ec.edu.bellini.sagab.modules.students.soap;

import ec.edu.bellini.sagab.modules.students.soap.dto.request.ImportarMatriculasXml;
import ec.edu.bellini.sagab.modules.students.soap.endpoint.MatriculaSoapEndpoint;
import ec.edu.bellini.sagab.modules.students.soap.mapper.MatriculaSoapMapper;
import jakarta.validation.Validation;
import jakarta.xml.bind.JAXBContext;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.w3c.dom.Element;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.validation.SchemaFactory;
import java.io.File;

import static org.junit.jupiter.api.Assertions.*;

class MatriculaSoapContractTest {

    private static Element cuerpoDelEjemplo() throws Exception {
        var fabrica = DocumentBuilderFactory.newInstance();
        fabrica.setNamespaceAware(true);
        fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var documento = fabrica.newDocumentBuilder()
                .parse(new File("../docs/ejemplos/importar-matriculas.soap.xml"));
        return (Element) documento
                .getElementsByTagNameNS(MatriculaSoapEndpoint.NAMESPACE, "importarMatriculasRequest").item(0);
    }

    @Test
    void elEjemploCumpleElXsdYSeConvierteEnSolicitudesValidas() throws Exception {
        var cuerpo = cuerpoDelEjemplo();
        SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
                .newSchema(new File("src/main/resources/soap/matriculas.xsd"))
                .newValidator().validate(new DOMSource(cuerpo));
        var xml = (ImportarMatriculasXml) JAXBContext.newInstance(ImportarMatriculasXml.class)
                .createUnmarshaller().unmarshal(cuerpo);
        var mapper = new MatriculaSoapMapper();
        var validator = Validation.buildDefaultValidatorFactory().getValidator();

        var solicitudes = xml.getEstudiantes().stream().map(mapper::aSolicitud).toList();

        assertEquals(2, solicitudes.size());
        solicitudes.forEach(s -> {
            assertTrue(validator.validate(s).isEmpty());
            assertNull(s.telefonoEstudiante());
            assertEquals(4, s.documentos().size());
        });
    }

    @Test
    void elEndpointSoloAdmiteSecretaria() {
        assertEquals("hasAnyRole('ADMIN','SUPER_ADMIN')",
                MatriculaSoapEndpoint.class.getAnnotation(PreAuthorize.class).value());
    }
}
