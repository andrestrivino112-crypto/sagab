package ec.edu.bellini.sagab.modules.payments.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class PaymentAutomationDtos {
    private PaymentAutomationDtos() {}

    public record BankRow(String identificador, LocalDate fecha, BigDecimal valor, String moneda,
            String referencia, String codigoEstudiante) {}

}
