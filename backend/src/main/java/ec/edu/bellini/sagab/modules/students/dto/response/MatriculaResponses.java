package ec.edu.bellini.sagab.modules.students.dto.response;

public final class MatriculaResponses {
    private MatriculaResponses() {}

    public record ImportacionResponse(int total, java.util.List<MatriculaResponse> matriculas) {}

    public record MatriculaResponse(
            Long idEstudiante,
            String codigo,
            String usuarioEstudiante,
            String canalActivacion,
            String enlaceActivacion) {}
}
