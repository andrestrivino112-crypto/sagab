package ec.edu.bellini.sagab.modules.students.soap.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.ws.InvalidXmlException;
import org.springframework.ws.soap.SoapMessageCreationException;

import java.io.IOException;

/**
 * Un XML ilegible (mal formado o con DOCTYPE) falla antes de llegar a Spring-WS y no puede
 * responderse como SOAP Fault. Sin esto, el despacho a /error lo mostraría como un 401.
 */
class XmlInvalidoFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (ServletException | RuntimeException e) {
            if (!esXmlInvalido(e) || response.isCommitted()) throw e;
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setContentType("text/plain;charset=UTF-8");
            response.getWriter().write("El mensaje SOAP no es un XML válido.");
        }
    }

    private boolean esXmlInvalido(Throwable error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof SoapMessageCreationException || causa instanceof InvalidXmlException) return true;
        }
        return false;
    }
}
