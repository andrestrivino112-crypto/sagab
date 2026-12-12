package ec.edu.bellini.sagab.modules.academic.dto.response;

import java.util.List;

public final class AsignacionDocenteResponses {
    private AsignacionDocenteResponses() {}

    public record AsignacionResponse(
            Long idAsignacion,
            Integer idParalelo,
            String paralelo,
            String nivel,
            String seccion,
            String anioLectivo,
            Integer idMateria,
            String materia,
            Integer idPeriodo,
            String periodo,
            boolean periodoActivo,
            Long idDocente,
            String docente) {}

    public record DocenteOpcion(Long idDocente, Long idUsuario, String nombre, String email) {}

    public record MateriaOpcion(Integer idMateria, String codigo, String nombre, String area) {}

    public record ParaleloOpcion(Integer idParalelo, String nivel, String seccion, String anioLectivo, String etiqueta) {}

    public record PeriodoOpcion(Integer idPeriodo, String nombre, String anioLectivo, String etiqueta, boolean activo) {}

    public record CatalogosResponse(List<DocenteOpcion> docentes, List<MateriaOpcion> materias,
                                    List<ParaleloOpcion> paralelos, List<PeriodoOpcion> periodos) {}
}
