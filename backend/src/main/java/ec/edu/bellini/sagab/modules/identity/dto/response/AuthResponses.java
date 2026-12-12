package ec.edu.bellini.sagab.modules.identity.dto.response;

import java.util.List;

public final class AuthResponses {
    private AuthResponses() {}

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

    /** Token renovado después de cambiar la contraseña. La rotación invalida las demás sesiones
     * sin expulsar del flujo obligatorio al navegador que acaba de completar el cambio. */
    public record CambiarClaveResponse(String accessToken) {
        @Override
        public String toString() { return "CambiarClaveResponse[accessToken=***]"; }
    }
}
