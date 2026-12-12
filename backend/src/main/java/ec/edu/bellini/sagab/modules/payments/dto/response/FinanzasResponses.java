package ec.edu.bellini.sagab.modules.payments.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class FinanzasResponses {
    private FinanzasResponses() {}

    public record PagoResponse(
            Long idPago, BigDecimal valorPagado, String metodo,
            String numeroRecibo, OffsetDateTime fechaPago, String estadoRevision) {}

    public record ObligacionResponse(
            Long idObligacion, String rubro, String tipo, LocalDate mes,
            BigDecimal valor, LocalDate fechaVencimiento, String estado,
            PagoResponse pago, BigDecimal totalAprobado, BigDecimal saldoPendiente,
            BigDecimal totalEnRevision, List<PagoResponse> historialPagos) {}

    /** Motivo de pago disponible (rubro del año lectivo vigente) — selector en el Portal Familiar. */
    public record RubroResponse(Integer idRubro, String nombre, String tipo, BigDecimal valor) {}

    /** Fila de la cola de revisión del admin: un pago por transferencia EN_REVISION. */
    public record PagoRevisionResponse(
            Long idPago, Long idObligacion, String estudiante, String rubro,
            BigDecimal valorPagado, String bancoOrigen, String asunto, String numeroReferencia,
            OffsetDateTime fechaPago, String comprobanteNombreOriginal, String estadoRevision,
            String observacionesAdmin) {}

    /** Fila del drill-down "Estudiantes en mora" del Dashboard — un registro por estudiante,
     * agregando todas sus obligaciones VENCIDO. */
    public record EstudianteMoraResponse(
            Long idEstudiante, String codigo, String nombreCompleto, String paralelo,
            String representante, String representanteTelefono, String representanteEmail,
            BigDecimal valorPendiente, LocalDate fechaVencimientoMasAntigua, long obligacionesVencidas) {}

    /** Una fila por estudiante con obligaciones PENDIENTE o VENCIDO. El valor descuenta pagos
     * aprobados parciales y por eso representa el saldo real, no la suma nominal original. */
    public record ValorPendienteResponse(
            Long idEstudiante, String codigo, String nombreCompleto,
            String curso, String paralelo, String representante,
            String representanteEmail, String representanteTelefono,
            BigDecimal valorTotalPendiente, long cantidadObligaciones,
            long obligacionesVencidas, LocalDate fechaVencimientoMasAntigua) {}
}
