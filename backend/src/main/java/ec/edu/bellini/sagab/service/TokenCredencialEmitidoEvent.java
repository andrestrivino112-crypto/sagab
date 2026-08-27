package ec.edu.bellini.sagab.service;

import ec.edu.bellini.sagab.model.TokenCredencial;

/** El token en claro existe únicamente en memoria hasta construir el correo. */
public record TokenCredencialEmitidoEvent(
        Long idToken,
        TokenCredencial.Tipo tipo,
        String token,
        String destinatario,
        String codigoMatricula,
        String usuario) {
}
