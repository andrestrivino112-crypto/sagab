package ec.edu.bellini.sagab.modules.students.dto.request;

import jakarta.validation.constraints.*;

public record ConsultaMatriculasRequest(
        @Size(max = 120) String q,
        @Pattern(regexp = "\\d{4}-\\d{4}") String anioLectivo,
        @Size(max = 30) String curso,
        @Pattern(regexp = "[A-Z]") String paralelo,
        Orden orden,
        @Min(0) Integer pagina,
        @Min(1) @Max(100) Integer tamano) {
    public enum Orden { CURSO, NOMBRE, RECIENTES }

    public ConsultaMatriculasRequest {
        q = q == null ? "" : q.strip();
        orden = orden == null ? Orden.CURSO : orden;
        pagina = pagina == null ? 0 : pagina;
        tamano = tamano == null ? 20 : tamano;
    }
}
