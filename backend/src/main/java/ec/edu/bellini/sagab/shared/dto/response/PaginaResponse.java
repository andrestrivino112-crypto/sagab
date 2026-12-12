package ec.edu.bellini.sagab.shared.dto.response;

import java.util.List;

public record PaginaResponse<T>(List<T> contenido, int pagina, int tamano, long totalElementos, long totalPaginas) {
    public static <T> PaginaResponse<T> de(List<T> contenido, int pagina, int tamano, long total) {
        return new PaginaResponse<>(contenido, pagina, tamano, total, (total + tamano - 1) / tamano);
    }
}
