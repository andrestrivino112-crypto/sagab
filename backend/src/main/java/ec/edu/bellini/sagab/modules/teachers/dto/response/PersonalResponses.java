package ec.edu.bellini.sagab.modules.teachers.dto.response;

/** Alta de cuentas de Secretaría (ADMIN) y Docente desde el panel de Personal. */
public final class PersonalResponses {
    private PersonalResponses() {}

    /** Respuesta segura: confirma la cuenta creada sin devolver credenciales ni enlaces. */
    public record PersonalResponse(
            Long idUsuario, String nombreCompleto, String username, String email, String rol) {}

    public record PersonalResumen(
            Long idUsuario, String nombreCompleto, String username, String email, String rol, String estado) {}
}
