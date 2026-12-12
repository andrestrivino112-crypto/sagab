package ec.edu.bellini.sagab.modules.identity.dto.response;

import java.time.OffsetDateTime;
import java.util.List;

/** Contratos exclusivos de gestión de cuentas. Nunca incluyen hash ni cédula completa; el enlace
 * de un solo uso solo aparece en modo ADMIN_LINK y la respuesta se sirve con no-store. */
public final class SuperAdminResponses {
    private SuperAdminResponses() {}

    public record UsuarioCuenta(
            Long idUsuario,
            String nombreCompleto,
            String username,
            String email,
            List<String> roles,
            String estado,
            String cedulaEnmascarada,
            OffsetDateTime ultimoAcceso,
            OffsetDateTime creadoEn,
            boolean debeCambiarClave,
            boolean esCuentaActual) {}

    public record PaginaUsuarios(
            List<UsuarioCuenta> contenido,
            int pagina,
            int tamano,
            long totalElementos,
            int totalPaginas) {}

    /** En ADMIN_LINK/BOTH el enlace se muestra una sola vez; en EMAIL permanece nulo. */
    public record CredencialEmitidaResponse(String canal, String enlaceCredencial) {}
}
