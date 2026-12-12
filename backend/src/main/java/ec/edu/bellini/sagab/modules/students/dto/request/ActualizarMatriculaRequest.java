package ec.edu.bellini.sagab.modules.students.dto.request;

import jakarta.validation.constraints.*;

public record ActualizarMatriculaRequest(
        @NotBlank(message = "Campo obligatorio") @Size(min = 8, max = 150, message = "Entre {min} y {max} caracteres")
        String direccion,
        @Pattern(regexp = "09\\d{8}|0[2-7]\\d{7}|", message = "Teléfono inválido (celular 09… o fijo 02…07)")
        String telefonoEstudiante,
        @NotBlank(message = "Campo obligatorio") @Size(min = 5, max = 150, message = "Entre {min} y {max} caracteres")
        @Pattern(regexp = "(?s).*\\d{7,}.*", message = "Incluya nombre y un teléfono de contacto")
        String contactoEmergencia,
        @Size(max = 150, message = "Máximo {max} caracteres") String institucionProcedencia,
        @Pattern(regexp = "(?:A|B|AB|O)[+-]|", message = "Tipo de sangre no válido") String tipoSangre,
        @Size(max = 500, message = "Máximo {max} caracteres") String condicionMedica) {
    public ActualizarMatriculaRequest {
        direccion = direccion == null ? null : direccion.strip();
        contactoEmergencia = contactoEmergencia == null ? null : contactoEmergencia.strip();
    }
}
