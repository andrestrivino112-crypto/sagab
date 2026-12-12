package ec.edu.bellini.sagab.modules.academic.dto.response;

public final class ParaleloResponses {
    private ParaleloResponses() {}

    public record ParaleloResponse(Integer id, String nivel, String seccion, String anioLectivo, String etiqueta) {}
}
