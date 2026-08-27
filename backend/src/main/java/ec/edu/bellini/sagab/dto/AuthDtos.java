package ec.edu.bellini.sagab.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public class AuthDtos {

    public record LoginRequest(
            @NotBlank @Size(max = 40, message = "El usuario no puede superar 40 caracteres") String usuario,
            @NotBlank @Size(max = 72, message = "La contraseña no puede superar 72 caracteres") String password) {
        @Override
        public String toString() {
            return "LoginRequest[usuario=" + usuario + ", password=***]";
        }
    }

    public record TokenResponse(
            String accessToken,
            String tokenType,
            long expiraEnMinutos,
            String nombre,
            List<String> roles,
            boolean debeCambiarClave) {
        @Override
        public String toString() {
            return "TokenResponse[accessToken=***, tokenType=" + tokenType
                    + ", expiraEnMinutos=" + expiraEnMinutos
                    + ", nombre=" + nombre
                    + ", roles=" + roles
                    + ", debeCambiarClave=" + debeCambiarClave + "]";
        }
    }

    /** Igual que TokenResponse sin el token (no se emite uno nuevo) — usado por /auth/me para
     * reconstruir la sesión del frontend a partir de un access token ya válido, p. ej. al recargar
     * la página, sin obligar a un nuevo login mientras el token no haya expirado. */
    public record SesionResponse(String nombre, List<String> roles, boolean debeCambiarClave) {}

    public record CambiarClaveRequest(
            @NotBlank @Size(max = 72, message = "La contraseña actual no puede superar 72 caracteres") String claveActual,
            @NotBlank @Size(min = 8, max = 64,
                    message = "La nueva contraseña debe tener entre 8 y 64 caracteres") String claveNueva) {
        @Override
        public String toString() {
            return "CambiarClaveRequest[claveActual=***, claveNueva=***]";
        }
    }

    /** Token renovado después de cambiar la contraseña. La rotación invalida las demás sesiones
     * sin expulsar del flujo obligatorio al navegador que acaba de completar el cambio. */
    public record CambiarClaveResponse(String accessToken) {
        @Override
        public String toString() { return "CambiarClaveResponse[accessToken=***]"; }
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
