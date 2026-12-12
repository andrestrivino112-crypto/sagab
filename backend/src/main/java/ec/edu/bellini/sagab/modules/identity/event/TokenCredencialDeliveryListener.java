package ec.edu.bellini.sagab.modules.identity.event;

import ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.identity.service.TokenCredencialEstadoService;
import ec.edu.bellini.sagab.modules.notifications.service.EmailService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

/** Envía la invitación únicamente después del commit que creó el token. */
@Component
public class TokenCredencialDeliveryListener {

    private static final Logger log = LoggerFactory.getLogger(TokenCredencialDeliveryListener.class);

    private final EmailService email;
    private final TokenCredencialEstadoService estados;
    private final ExecutorService executor;
    private final String webPublica;
    private final String modoEntrega;

    public TokenCredencialDeliveryListener(
            EmailService email,
            TokenCredencialEstadoService estados,
            @Qualifier("credentialDeliveryExecutor") ExecutorService executor,
            @Value("${sagab.public-url:${SAGAB_PUBLIC_URL:http://localhost:8088}}")
            String webPublica,
            @Value("${sagab.invitaciones.modo-envio:EMAIL}") String modoEntrega) {
        this.email = email;
        this.estados = estados;
        this.executor = executor;
        this.webPublica = quitarBarraFinal(webPublica);
        this.modoEntrega = normalizarModo(modoEntrega);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void encolar(TokenCredencialEmitidoEvent evento) {
        if ("ADMIN_LINK".equals(modoEntrega)) {
            estados.enviado(evento.idToken());
            return;
        }
        try {
            executor.execute(() -> entregar(evento));
        } catch (RejectedExecutionException e) {
            estados.fallido(evento.idToken());
            log.warn("Cola de correos de credenciales llena; token {} quedó pendiente de reenvío",
                    evento.idToken());
        }
    }

    private void entregar(TokenCredencialEmitidoEvent evento) {
        String ruta = evento.tipo() == ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial.Tipo.ACTIVACION
                ? "activar-cuenta" : "restablecer-clave";
        String enlace = webPublica + "/#/" + ruta + "?token=" + evento.token();
        boolean esMatricula = evento.tipo()
                == ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial.Tipo.ACTIVACION
                && evento.codigoMatricula() != null;
        String asunto = esMatricula
                ? "Matrícula SAGAB registrada · " + evento.codigoMatricula()
                : evento.tipo() == ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial.Tipo.ACTIVACION
                    ? "Active su cuenta SAGAB" : "Recupere su acceso a SAGAB";
        String cuerpo = esMatricula
                ? "La matrícula fue registrada correctamente.\n\n"
                    + "Código de matrícula: " + evento.codigoMatricula() + "\n"
                    + "Usuario del estudiante: " + evento.usuario() + "\n\n"
                    + "Abra este enlace de un solo uso para establecer la contraseña:\n"
                    + enlace + "\n\nNo comparta este enlace. Si no reconoce la matrícula, contacte a la institución."
                : "Use el siguiente enlace de un solo uso para establecer su contraseña:\n\n"
                    + enlace + "\n\nSi usted no solicitó esta acción, ignore este mensaje.";
        try {
            email.enviar(evento.destinatario(), asunto, cuerpo);
            estados.enviado(evento.idToken());
        } catch (RuntimeException e) {
            estados.fallido(evento.idToken());
            // No registrar correo, enlace, token ni mensaje de la excepción SMTP.
            log.warn("No se pudo entregar un correo de credenciales para el token {}",
                    evento.idToken());
        }
    }

    private static String quitarBarraFinal(String valor) {
        if (valor == null) return "";
        return valor.endsWith("/") ? valor.substring(0, valor.length() - 1) : valor;
    }

    private static String normalizarModo(String valor) {
        String modo = valor == null ? "" : valor.trim().toUpperCase(java.util.Locale.ROOT);
        if (!"EMAIL".equals(modo) && !"ADMIN_LINK".equals(modo) && !"BOTH".equals(modo)) {
            throw new IllegalArgumentException(
                    "sagab.invitaciones.modo-envio debe ser EMAIL, ADMIN_LINK o BOTH");
        }
        return modo;
    }
}
