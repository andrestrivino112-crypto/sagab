package ec.edu.bellini.sagab.modules.virtualclassrooms.service;

import ec.edu.bellini.sagab.modules.virtualclassrooms.dto.response.AulaVirtualResponses;

import java.time.Instant;

/** Credenciales de reunión: el servicio de aplicación decide previamente sala, identidad y rol. */
public interface VideoconferenciaProvider {
    AulaVirtualResponses.ProveedorResponse estado();
    AulaVirtualResponses.AccesoResponse emitirAcceso(String sala, Long idUsuario, String nombre,
                                               boolean moderador, Instant ahora, Instant expira);
}
