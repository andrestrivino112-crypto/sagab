package ec.edu.bellini.sagab.modules.teachers.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Alta de cuentas de Secretaría (ADMIN) y Docente desde el panel de Personal. */
public final class PersonalRequests {
    private PersonalRequests() {}

    public record CrearPersonalRequest(
            @NotBlank @Size(min = 3, max = 80) String nombres,
            @NotBlank @Size(min = 3, max = 80) String apellidos,
            @NotBlank @Pattern(regexp = "\\d{10}") String cedula,
            @NotBlank @Email @Size(max = 120) String email,
            @Pattern(regexp = "09\\d{8}|0[2-7]\\d{7}|") String telefono,
            @NotBlank @Pattern(regexp = "ADMIN|DOCENTE", message = "rol debe ser ADMIN o DOCENTE") String rol,
            @Size(max = 80) String tituloDocente) {}
}
