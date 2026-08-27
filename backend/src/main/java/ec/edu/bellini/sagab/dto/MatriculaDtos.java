package ec.edu.bellini.sagab.dto;

import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;

public class MatriculaDtos {

    public record MatriculaRequest(
            @NotBlank @Size(min = 3, max = 80) String estudianteNombres,
            @NotBlank @Size(min = 3, max = 80) String estudianteApellidos,
            @NotBlank @Pattern(regexp = "\\d{10}") String estudianteCedula,
            @NotNull @Past LocalDate fechaNacimiento,
            @NotBlank @Pattern(regexp = "[MFO]") String genero,
            @NotBlank @Size(max = 30) String nivel,
            @NotBlank @Size(max = 1) @Pattern(regexp = "[A-Z]") String seccion,
            @NotBlank @Pattern(regexp = "\\d{4}-\\d{4}") String anioLectivo,
            @Size(max = 150) String institucionProcedencia,
            @NotBlank @Size(min = 8, max = 150) String direccion,
            @Pattern(regexp = "09\\d{8}|0[2-7]\\d{7}|") String telefonoEstudiante,
            @Pattern(regexp = "(?:A|B|AB|O)[+-]|", message = "tipoSangre debe ser un tipo real o estar vacío")
            String tipoSangre,
            @Size(max = 500) String condicionMedica,

            @NotBlank @Size(min = 3, max = 80) String representanteNombres,
            @NotBlank @Size(min = 3, max = 80) String representanteApellidos,
            @NotBlank @Pattern(regexp = "\\d{10}") String representanteCedula,
            @NotBlank @Size(max = 30) String parentesco,
            @NotBlank @Email @Size(max = 120) String representanteEmail,
            @NotBlank @Pattern(regexp = "09\\d{8}|0[2-7]\\d{7}") String representanteTelefono,
            @NotBlank @Size(min = 5, max = 150) String contactoEmergencia,

            @NotNull @Size(min = 4, max = 4) List<String> documentos) {}

    public record MatriculaResponse(
            Long idEstudiante,
            String codigo,
            String usuarioEstudiante,
            String canalActivacion,
            String enlaceActivacion) {}
}
