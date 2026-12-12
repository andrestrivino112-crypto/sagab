package ec.edu.bellini.sagab.modules.students.soap.config;

import ec.edu.bellini.sagab.modules.students.soap.endpoint.MatriculaSoapEndpoint;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.config.annotation.WsConfigurer;
import org.springframework.ws.server.EndpointInterceptor;
import org.springframework.ws.wsdl.wsdl11.DefaultWsdl11Definition;
import org.springframework.xml.xsd.SimpleXsdSchema;
import org.springframework.xml.xsd.XsdSchema;

import java.util.List;

/**
 * Infraestructura SOAP (contrato primero). El servlet lo registra Spring Boot en
 * {@code spring.webservices.path}; el WSDL se genera desde el XSD en /api/soap/matriculas.wsdl.
 */
@Configuration
public class MatriculaSoapConfig implements WsConfigurer {

    @Bean
    public XsdSchema matriculasSchema() {
        return new SimpleXsdSchema(new ClassPathResource("soap/matriculas.xsd"));
    }

    /** El nombre del bean define la ruta del WSDL. */
    @Bean(name = "matriculas")
    public DefaultWsdl11Definition matriculasWsdl(XsdSchema matriculasSchema,
                                                  @Value("${sagab.public-url}") String urlPublica) {
        var wsdl = new DefaultWsdl11Definition();
        wsdl.setPortTypeName("MatriculasPort");
        // URL pública fija: tras el proxy, la cabecera Host no conserva el puerto.
        wsdl.setLocationUri(urlPublica.replaceAll("/+$", "") + "/api/soap");
        wsdl.setTargetNamespace(MatriculaSoapEndpoint.NAMESPACE);
        wsdl.setSchema(matriculasSchema);
        return wsdl;
    }

    @Bean
    public FilterRegistrationBean<XmlInvalidoFilter> xmlInvalidoSoapFilter() {
        var registro = new FilterRegistrationBean<>(new XmlInvalidoFilter());
        registro.addUrlPatterns("/api/soap", "/api/soap/*");
        return registro;
    }

    @Override
    public void addInterceptors(List<EndpointInterceptor> interceptores) {
        var validacion = new ValidacionXsdInterceptor(new ClassPathResource("soap/matriculas.xsd"));
        try {
            validacion.afterPropertiesSet();
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo preparar la validación XSD", e);
        }
        interceptores.add(validacion);
    }
}
