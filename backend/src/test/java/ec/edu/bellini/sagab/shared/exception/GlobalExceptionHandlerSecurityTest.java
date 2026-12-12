package ec.edu.bellini.sagab.shared.exception;

import ec.edu.bellini.sagab.modules.audit.service.EventoSeguridadService;
import ec.edu.bellini.sagab.shared.web.ClientIpResolver;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.LockedException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class GlobalExceptionHandlerSecurityTest {

    @Test
    void cuentaBloqueadaNoSeDistingueDeCredencialesInvalidas() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(
                mock(EventoSeguridadService.class), new ClientIpResolver(""));

        var respuesta = handler.bloqueada(new LockedException("Cuenta INACTIVO"));

        assertEquals(401, respuesta.getStatusCode().value());
        assertEquals("Credenciales inválidas", respuesta.getBody().get("mensaje"));
    }
}
