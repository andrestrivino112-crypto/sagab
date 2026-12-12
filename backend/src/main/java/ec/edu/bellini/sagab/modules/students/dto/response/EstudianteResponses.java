package ec.edu.bellini.sagab.modules.students.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class EstudianteResponses {
    private EstudianteResponses() {}

    public record EstudianteResumen(Long id, String codigo, String nombreCompleto) {}

    /** Igual que EstudianteResumen, pero con el paralelo — usado en Financiero y Portal Familiar. */
    public record EstudianteConParalelo(Long id, String codigo, String nombreCompleto, String paralelo) {}

    /** Nómina administrativa del año lectivo activo. */
    public record EstudianteMatriculado(
            Long idEstudiante,
            String codigo,
            String nombreCompleto,
            String cedula,
            LocalDate fechaNacimiento,
            String genero,
            String curso,
            String paralelo,
            String anioLectivo,
            String telefono,
            String tipoSangre,
            String condicionMedica,
            String institucionProcedencia,
            String contactoEmergencia,
            List<String> documentosEntregados,
            String representanteNombres,
            String representanteApellidos,
            String representanteCedula,
            String parentesco,
            String representanteEmail,
            String representanteTelefono,
            String direccion,
            Instant fechaMatricula) {}
}
