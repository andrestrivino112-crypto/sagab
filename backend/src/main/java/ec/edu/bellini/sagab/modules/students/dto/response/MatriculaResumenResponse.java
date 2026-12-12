package ec.edu.bellini.sagab.modules.students.dto.response;

import java.time.Instant;

public record MatriculaResumenResponse(
        Long idEstudiante, String codigo, String nombreCompleto, String cedula, String genero,
        String curso, String paralelo, String anioLectivo, String representanteNombres,
        String representanteApellidos, String representanteEmail, String representanteTelefono,
        Instant fechaMatricula, String origen) {}
