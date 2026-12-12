package ec.edu.bellini.sagab.modules.academic.dto.response;

public final class MateriaResponses {
    private MateriaResponses() {}

    /** Una materia del estudiante en el período académico vigente — "Mis materias" (Portal Familiar). */
    public record MateriaEstudianteResponse(
            Integer idMateria, String codigo, String nombre, String area,
            Long idAsignacion, String docente, int porcentajeAvance) {}
}
