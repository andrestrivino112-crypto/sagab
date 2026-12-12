package ec.edu.bellini.sagab.modules.identity.event;

import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.identity.service.TokenCredencialEstadoService;
import ec.edu.bellini.sagab.modules.notifications.service.EmailService;

import ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial;
import org.junit.jupiter.api.Test;

import java.util.concurrent.ExecutorService;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class TokenCredencialDeliveryListenerTest {

    @Test
    void adminLinkNoIntentaSmtpYMarcaElTokenComoEntregado() {
        EmailService email = mock(EmailService.class);
        TokenCredencialEstadoService estados = mock(TokenCredencialEstadoService.class);
        ExecutorService executor = mock(ExecutorService.class);
        TokenCredencialDeliveryListener listener = new TokenCredencialDeliveryListener(
                email, estados, executor, "https://sagab.example.com", "ADMIN_LINK");

        listener.encolar(new TokenCredencialEmitidoEvent(
                77L, TokenCredencial.Tipo.ACTIVACION,
                "token-opaco", "familia@example.com", "EST-0005", "estudiante.prueba"));

        verify(estados).enviado(77L);
        verifyNoInteractions(email, executor);
    }

    @Test
    void bothEnviaCorreoDeMatriculaConCodigoUsuarioYEnlaceSinOcultarElRespaldo() {
        EmailService email = mock(EmailService.class);
        TokenCredencialEstadoService estados = mock(TokenCredencialEstadoService.class);
        ExecutorService executor = mock(ExecutorService.class);
        doAnswer(invocacion -> {
            ((Runnable) invocacion.getArgument(0)).run();
            return null;
        }).when(executor).execute(any(Runnable.class));
        TokenCredencialDeliveryListener listener = new TokenCredencialDeliveryListener(
                email, estados, executor, "https://sagab.example.com", "BOTH");

        listener.encolar(new TokenCredencialEmitidoEvent(
                88L, TokenCredencial.Tipo.ACTIVACION, "token-opaco",
                "familia@example.com", "EST-0005", "estudiante.prueba"));

        var cuerpo = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(email).enviar(eq("familia@example.com"),
                eq("Matrícula SAGAB registrada · EST-0005"), cuerpo.capture());
        assertTrue(cuerpo.getValue().contains("Código de matrícula: EST-0005"));
        assertTrue(cuerpo.getValue().contains("Usuario del estudiante: estudiante.prueba"));
        assertTrue(cuerpo.getValue().contains(
                "https://sagab.example.com/#/activar-cuenta?token=token-opaco"));
        verify(estados).enviado(88L);
    }
}
