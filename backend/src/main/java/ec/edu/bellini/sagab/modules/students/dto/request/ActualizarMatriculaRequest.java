package ec.edu.bellini.sagab.modules.students.dto.request;

import jakarta.validation.constraints.*;

public record ActualizarMatriculaRequest(
        @NotBlank @Size(min = 8, max = 150) String direccion,
        @Pattern(regexp = "09\\d{8}|0[2-7]\\d{7}|") String telefonoEstudiante,
        @NotBlank @Size(min = 5, max = 150) String contactoEmergencia,
        @Size(max = 150) String institucionProcedencia,
        @Pattern(regexp = "(?:A|B|AB|O)[+-]|") String tipoSangre,
        @Size(max = 500) String condicionMedica) {
    public ActualizarMatriculaRequest {
        direccion = direccion == null ? null : direccion.strip();
        contactoEmergencia = contactoEmergencia == null ? null : contactoEmergencia.strip();
    }
}
