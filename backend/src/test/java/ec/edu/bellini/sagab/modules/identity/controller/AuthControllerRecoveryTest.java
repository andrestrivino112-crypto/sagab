package ec.edu.bellini.sagab.modules.identity.controller;

import ec.edu.bellini.sagab.modules.identity.dto.request.AuthRequests;

import ec.edu.bellini.sagab.modules.identity.service.AuthService;
import ec.edu.bellini.sagab.modules.identity.service.TokenCredencialService;
import ec.edu.bellini.sagab.shared.web.ClientIpResolver;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AuthControllerRecoveryTest {

    @Test
    void respuestaPublicaEsSiempre202YTienePisoTemporalConTrabajoDistinto() {
        TokenCredencialService credenciales = mock(TokenCredencialService.class);
        AuthController controller = new AuthController(mock(AuthService.class), credenciales,
                new ClientIpResolver(""));

        final int[] estadoInexistente = new int[1];
        Duration inexistente = medir(() -> estadoInexistente[0] = controller.solicitarRecuperacion(
                new AuthRequests.SolicitarRecuperacionRequest("nadie@example.com"))
                .getStatusCode().value());

        doAnswer(invocacion -> {
            Thread.sleep(35);
            return null;
        }).when(credenciales).solicitarRecuperacion("existe@example.com");
        final int[] estado = new int[1];
        Duration existente = medir(() -> estado[0] = controller.solicitarRecuperacion(
                new AuthRequests.SolicitarRecuperacionRequest("existe@example.com"))
                .getStatusCode().value());

        assertEquals(202, estadoInexistente[0]);
        assertEquals(202, estado[0]);
        assertTrue(inexistente.toMillis() >= 180);
        assertTrue(existente.toMillis() >= 180);
        assertTrue(Math.abs(inexistente.toMillis() - existente.toMillis()) < 80);
    }

    @Test
    void activacionYRecuperacionCompletadasResponden204SinDevolverToken() {
        TokenCredencialService credenciales = mock(TokenCredencialService.class);
        AuthController controller = new AuthController(mock(AuthService.class), credenciales,
                new ClientIpResolver(""));
        var request = new AuthRequests.CompletarCredencialRequest(
                "A".repeat(43), "Una frase extensa, privada y única #42");

        assertEquals(204, controller.completarActivacion(request).getStatusCode().value());
        assertEquals(204, controller.completarRecuperacion(request).getStatusCode().value());
        verify(credenciales).completarActivacion(request.token(), request.claveNueva());
        verify(credenciales).completarRecuperacion(request.token(), request.claveNueva());
    }

    private Duration medir(Runnable accion) {
        Instant inicio = Instant.now();
        accion.run();
        return Duration.between(inicio, Instant.now());
    }
}
