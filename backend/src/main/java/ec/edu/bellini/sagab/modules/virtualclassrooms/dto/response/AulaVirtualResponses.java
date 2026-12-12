package ec.edu.bellini.sagab.modules.virtualclassrooms.dto.response;

import java.time.OffsetDateTime;

public final class AulaVirtualResponses {
    private AulaVirtualResponses() {}

    public record ClaseResponse(Long idClase, Long idAsignacion, String titulo, String descripcion,
            OffsetDateTime inicio, OffsetDateTime fin, String estado, String materia, String docente,
            String paralelo, Integer idParalelo, String actividadPosterior, long version,
            long ingresosSolicitados, String recordatorioEstado) {}

    public record ProveedorResponse(String proveedor, boolean configurado, String mensaje) {}

    public record AccesoResponse(String proveedor, String dominio, String sala, String jwt,
            OffsetDateTime expiraEn, boolean moderador, String url) {}
}
