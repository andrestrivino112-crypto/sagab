package ec.edu.bellini.sagab.modules.students.soap.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.ws.context.MessageContext;
import org.springframework.ws.server.EndpointExceptionResolver;
import org.springframework.ws.soap.SoapBody;
import org.springframework.ws.soap.SoapMessage;

import java.util.Locale;
import java.util.NoSuchElementException;

/**
 * Convierte excepciones en SOAP Fault. Equivale a GlobalExceptionHandler: solo los errores
 * de validación llevan su mensaje; el resto es genérico para no filtrar detalles internos.
 */
@Component
public class MatriculaSoapFaultResolver implements EndpointExceptionResolver, Ordered {
    private static final Logger log = LoggerFactory.getLogger(MatriculaSoapFaultResolver.class);

    @Override
    public boolean resolveException(MessageContext contexto, Object endpoint, Exception e) {
        SoapBody cuerpo = ((SoapMessage) contexto.getResponse()).getSoapBody();
        Locale idioma = Locale.forLanguageTag("es");
        if (e instanceof IllegalArgumentException) {
            cuerpo.addClientOrSenderFault(e.getMessage(), idioma);
        } else if (e instanceof NoSuchElementException) {
            cuerpo.addClientOrSenderFault(e.getMessage(), idioma);
        } else if (e instanceof DataIntegrityViolationException) {
            cuerpo.addClientOrSenderFault("El registro está duplicado o incumple una restricción de datos", idioma);
        } else if (e instanceof AccessDeniedException) {
            cuerpo.addClientOrSenderFault("No tiene permisos para esta operación", idioma);
        } else {
            log.error("Error no controlado en el servicio SOAP ({})", e.getClass().getSimpleName());
            cuerpo.addServerOrReceiverFault("Error interno. Contacte al administrador.", idioma);
        }
        return true;
    }

    /** Debe actuar antes que los resolutores por defecto de Spring-WS. */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
