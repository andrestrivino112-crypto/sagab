package ec.edu.bellini.sagab.shared.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpResolverTest {

    @Test
    void ignoraCabecerasFalsificadasDesdeConexionNoConfiable() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.17");
        request.addHeader("CF-Connecting-IP", "203.0.113.99");
        request.addHeader("X-Forwarded-For", "203.0.113.98");

        assertEquals("198.51.100.17", resolver.resolver(request));
    }

    @Test
    void aceptaIpDeClienteSoloCuandoLaConexionInmediataEsProxyConfiable() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.20.30.40");
        request.addHeader("CF-Connecting-IP", "203.0.113.99");

        assertEquals("203.0.113.99", resolver.resolver(request));
    }

    @Test
    void descartaHostnamesYRecorreForwardedDesdeElProxyHaciaElCliente() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.20.30.40");
        request.addHeader("CF-Connecting-IP", "atacante.example");
        request.addHeader("X-Forwarded-For", "198.51.100.250, 203.0.113.7, 10.9.8.7");

        assertEquals("203.0.113.7", resolver.resolver(request));
    }

    @Test
    void noAceptaPrefijoXffInyectadoCuandoNginxAgregaLaIpRealALaDerecha() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.20.30.40");
        request.addHeader("X-Forwarded-For", "198.51.100.250, 203.0.113.44");

        assertEquals("203.0.113.44", resolver.resolver(request));
    }
}
