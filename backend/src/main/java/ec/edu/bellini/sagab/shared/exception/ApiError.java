package ec.edu.bellini.sagab.shared.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.Map;

/** Cuerpo único de error REST. {@code errores} lleva el mensaje de cada campo rechazado. */
public record ApiError(String timestamp, int status, String mensaje,
                       @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, String> errores) {

    public static ApiError de(int status, String mensaje, Map<String, String> errores) {
        return new ApiError(OffsetDateTime.now().toString(), status, mensaje, errores);
    }
}
