package ec.edu.bellini.sagab.modules.students.soap.config;

import org.springframework.core.io.Resource;
import org.springframework.ws.context.MessageContext;
import org.springframework.ws.soap.SoapMessage;
import org.springframework.ws.soap.server.endpoint.interceptor.PayloadValidatingInterceptor;
import org.xml.sax.SAXParseException;

import java.util.Locale;

/** Valida la solicitud contra el XSD sin devolver ni registrar los valores recibidos. */
class ValidacionXsdInterceptor extends PayloadValidatingInterceptor {

    ValidacionXsdInterceptor(Resource esquema) {
        setSchema(esquema);
        setValidateRequest(true);
    }

    @Override
    protected boolean handleRequestValidationErrors(MessageContext contexto, SAXParseException[] errores) {
        ((SoapMessage) contexto.getResponse()).getSoapBody().addClientOrSenderFault(
                "La solicitud no cumple el contrato XSD del servicio.", Locale.forLanguageTag("es"));
        return false;
    }
}
