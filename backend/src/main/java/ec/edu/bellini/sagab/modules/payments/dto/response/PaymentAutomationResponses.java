package ec.edu.bellini.sagab.modules.payments.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class PaymentAutomationResponses {
    private PaymentAutomationResponses() {}

    public record Policy(long id, int idPeriodo, int idRubro, String rubro, String periodo,
            BigDecimal valorBase, LocalDate mesInicio, LocalDate mesFin,
            int diaVencimiento, int diasRecordatorio, boolean automatica) {}

    public record Benefit(long id, long idPolitica, long idEstudiante, String estudiante,
            String categoria, String tipo, BigDecimal valor, LocalDate mesInicio, LocalDate mesFin) {}

    public record Generation(int creadas, LocalDate mes) {}

    public record ImportResult(long idImportacion, int nuevos, int reutilizados) {}

    public record Movement(long id, String aliasCuenta, String identificador, LocalDate fecha,
            BigDecimal valor, String moneda, String referencia, String codigoEstudiante,
            String estado, Long idPago, Long idObligacion, List<Suggestion> sugerencias) {}

    public record Suggestion(long idObligacion, String estudiante, String rubro, LocalDate mes,
            BigDecimal saldoPendiente, Long idPago, boolean referenciaExacta) {}

    public record Reconciliation(long idMovimiento, long idPago, long idObligacion, String estado) {}

    public record Summary(BigDecimal recaudado, BigDecimal pendiente, BigDecimal vencido,
            long pagosEnRevision, long movimientosEnRevision, long obligacionesVencidas) {}

    public record MonthlyTrend(LocalDate mes,BigDecimal recaudado,BigDecimal emitido,BigDecimal pendiente,long obligaciones,long vencidas) {}

    public record PeriodComparison(String periodo,BigDecimal emitido,BigDecimal recaudado,BigDecimal pendiente,long obligaciones,long vencidas) {}

    public record Analytics(List<MonthlyTrend> meses,List<PeriodComparison> periodos) {}

    public record JobStatus(String clave,String tipo,String estado,int intentos,String ultimoErrorCodigo) {}

    public record Capabilities(boolean ocrConfigurado, boolean conciliacionAutomatica, String detalle) {}

    public record PreferencesResponse(boolean estudiante, boolean representante, boolean admin, boolean superAdmin) {}
}
