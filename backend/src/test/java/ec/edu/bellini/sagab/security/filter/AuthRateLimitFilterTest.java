package ec.edu.bellini.sagab.security.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.bellini.sagab.shared.web.ClientIpResolver;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class AuthRateLimitFilterTest {

    @Test
    void devuelve429ConRetryAfterAlSuperarRecuperacionPublica() throws Exception {
        AuthRateLimitFilter filter = new AuthRateLimitFilter(
                new ClientIpResolver(""), new ObjectMapper());
        FilterChain chain = mock(FilterChain.class);

        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest request = request("/api/auth/recuperacion/solicitar");
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(request, response, chain);
            assertEquals(200, response.getStatus());
        }

        MockHttpServletRequest bloqueada = request("/api/auth/recuperacion/solicitar");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(bloqueada, response, chain);

        assertEquals(429, response.getStatus());
        assertTrue(Long.parseLong(response.getHeader("Retry-After")) >= 1);
        assertTrue(response.getContentAsString().contains("Demasiadas solicitudes"));
        verify(chain, times(5)).doFilter(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    private MockHttpServletRequest request(String ruta) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", ruta);
        request.setRequestURI(ruta);
        request.setRemoteAddr("198.51.100.23");
        return request;
    }
}
