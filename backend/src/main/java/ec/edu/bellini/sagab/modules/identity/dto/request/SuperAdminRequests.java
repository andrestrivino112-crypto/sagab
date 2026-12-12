package ec.edu.bellini.sagab.modules.identity.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Contratos exclusivos de gestión de cuentas. Nunca incluyen hash ni cédula completa; el enlace
 * de un solo uso solo aparece en modo ADMIN_LINK y la respuesta se sirve con no-store. */
public final class SuperAdminRequests {
    private SuperAdminRequests() {}

    public record CambiarEstadoRequest(
            @NotBlank
            @Pattern(regexp = "ACTIVO|INACTIVO",
                    message = "estado debe ser ACTIVO o INACTIVO")
            String estado) {}
}
