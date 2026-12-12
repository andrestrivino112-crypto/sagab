package ec.edu.bellini.sagab.modules.payments.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class ReceiptAnalysisResponses {
    private ReceiptAnalysisResponses() {}

    public record Analysis(Long idPago,String estado,int intentos,BigDecimal importeSugerido,
        LocalDate fechaSugerida,String referenciaSugerida,BigDecimal confianza,String ultimoErrorCodigo) {}
}
