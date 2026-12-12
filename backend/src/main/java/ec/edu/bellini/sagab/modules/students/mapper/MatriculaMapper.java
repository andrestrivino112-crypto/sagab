package ec.edu.bellini.sagab.modules.students.mapper;

import ec.edu.bellini.sagab.modules.students.dto.response.EstudianteResponses.EstudianteMatriculado;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository.MatriculadoProjection;
import java.util.Arrays;
import java.util.List;

public final class MatriculaMapper {
    private MatriculaMapper() {}

    public static EstudianteMatriculado ficha(MatriculadoProjection e) {
        return new EstudianteMatriculado(
                e.getIdEstudiante(), e.getCodigo(), e.getNombreCompleto(),
                e.getCedula(), e.getFechaNacimiento(), e.getGenero(),
                e.getCurso(), e.getParalelo(), e.getAnioLectivo(),
                e.getTelefono(), e.getTipoSangre(), e.getCondicionMedica(),
                e.getInstitucionProcedencia(), e.getContactoEmergencia(),
                documentos(e.getDocumentosEntregados()), e.getRepresentanteNombres(),
                e.getRepresentanteApellidos(), e.getRepresentanteCedula(),
                e.getParentesco(), e.getRepresentanteEmail(),
                e.getRepresentanteTelefono(), e.getDireccion(), e.getFechaMatricula());
    }

    private static List<String> documentos(String valor) {
        if (valor == null || valor.isBlank()) return List.of();
        return Arrays.stream(valor.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .distinct()
                .toList();
    }
}
