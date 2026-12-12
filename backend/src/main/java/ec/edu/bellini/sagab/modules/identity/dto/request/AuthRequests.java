package ec.edu.bellini.sagab.modules.identity.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthRequests {
    private AuthRequests() {}

    public record LoginRequest(
            @NotBlank @Size(max = 40, message = "El usuario no puede superar 40 caracteres") String usuario,
            @NotBlank @Size(max = 72, message = "La contraseña no puede superar 72 caracteres") String password) {
        @Override
        public String toString() {
            return "LoginRequest[usuario=" + usuario + ", password=***]";
        }
    }

    public record CambiarClaveRequest(
            @NotBlank @Size(max = 72, message = "La contraseña actual no puede superar 72 caracteres") String claveActual,
            @NotBlank @Size(min = 8, max = 64,
                    message = "La nueva contraseña debe tener entre 8 y 64 caracteres") String claveNueva) {
        @Override
        public String toString() {
            return "CambiarClaveRequest[claveActual=***, claveNueva=***]";
        }
    }

    public record SolicitarRecuperacionRequest(
            @NotBlank @Size(max = 120) String identificador) {}

    public record CompletarCredencialRequest(
            @NotBlank @Size(min = 40, max = 200) String token,
            @NotBlank @Size(min = 8, max = 64,
                    message = "La nueva contraseña debe tener entre 8 y 64 caracteres")
            String claveNueva) {
        @Override
        public String toString() {
            return "CompletarCredencialRequest[token=***, claveNueva=***]";
        }
    }
}
