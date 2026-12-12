package ec.edu.bellini.sagab.modules.students.dto.request;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;

public final class MatriculaRequests {
    private MatriculaRequests() {}

    private static final String NOMBRE = "[\\p{L}' \\-]*";
    private static final String TELEFONO = "09\\d{8}|0[2-7]\\d{7}";
    private static final String REQUERIDO = "Campo obligatorio";
    private static final String SOLO_LETRAS = "Use solo letras y espacios";
    private static final String TELEFONO_MAL = "Teléfono inválido (celular 09… o fijo 02…07)";

    public record MatriculaRequest(
            @NotBlank(message = REQUERIDO) @Size(min = 3, max = 80, message = "Entre {min} y {max} caracteres")
            @Pattern(regexp = NOMBRE, message = SOLO_LETRAS) String estudianteNombres,
            @NotBlank(message = REQUERIDO) @Size(min = 3, max = 80, message = "Entre {min} y {max} caracteres")
            @Pattern(regexp = NOMBRE, message = SOLO_LETRAS) String estudianteApellidos,
            @NotBlank(message = REQUERIDO) @Pattern(regexp = "\\d{10}", message = "La cédula tiene 10 dígitos")
            String estudianteCedula,
            @NotNull(message = REQUERIDO) @Past(message = "La fecha debe ser anterior a hoy") LocalDate fechaNacimiento,
            @NotBlank(message = REQUERIDO) @Pattern(regexp = "[MFO]", message = "Use M, F u O") String genero,
            @NotBlank(message = REQUERIDO) @Size(max = 30, message = "Máximo {max} caracteres") String nivel,
            @NotBlank(message = REQUERIDO) @Pattern(regexp = "[A-Z]", message = "La sección es una letra mayúscula")
            String seccion,
            @NotBlank(message = REQUERIDO) @Pattern(regexp = "\\d{4}-\\d{4}", message = "Formato AAAA-AAAA")
            String anioLectivo,
            @Size(max = 150, message = "Máximo {max} caracteres") String institucionProcedencia,
            @NotBlank(message = REQUERIDO) @Size(min = 8, max = 150, message = "Entre {min} y {max} caracteres")
            String direccion,
            @Pattern(regexp = TELEFONO + "|", message = TELEFONO_MAL) String telefonoEstudiante,
            @Pattern(regexp = "(?:A|B|AB|O)[+-]|", message = "Tipo de sangre no válido")
            String tipoSangre,
            @Size(max = 500, message = "Máximo {max} caracteres") String condicionMedica,

            @NotBlank(message = REQUERIDO) @Size(min = 3, max = 80, message = "Entre {min} y {max} caracteres")
            @Pattern(regexp = NOMBRE, message = SOLO_LETRAS) String representanteNombres,
            @NotBlank(message = REQUERIDO) @Size(min = 3, max = 80, message = "Entre {min} y {max} caracteres")
            @Pattern(regexp = NOMBRE, message = SOLO_LETRAS) String representanteApellidos,
            @NotBlank(message = REQUERIDO) @Pattern(regexp = "\\d{10}", message = "La cédula tiene 10 dígitos")
            String representanteCedula,
            @NotBlank(message = REQUERIDO) @Size(max = 30, message = "Máximo {max} caracteres") String parentesco,
            @NotBlank(message = REQUERIDO) @Email(regexp = "[^@\\s]+@[^@\\s]+\\.[^@\\s]+", message = "Correo no válido")
            @Size(max = 120, message = "Máximo {max} caracteres") String representanteEmail,
            @NotBlank(message = REQUERIDO) @Pattern(regexp = TELEFONO, message = TELEFONO_MAL)
            String representanteTelefono,
            @NotBlank(message = REQUERIDO) @Size(min = 5, max = 150, message = "Entre {min} y {max} caracteres")
            @Pattern(regexp = "(?s).*\\d{7,}.*", message = "Incluya nombre y un teléfono de contacto")
            String contactoEmergencia,

            @NotNull(message = REQUERIDO) @Size(min = 4, max = 4, message = "Confirme los 4 documentos")
            List<String> documentos) {}
}
