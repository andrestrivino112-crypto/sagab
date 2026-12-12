package ec.edu.bellini.sagab.modules.payments.repository;

import ec.edu.bellini.sagab.modules.payments.service.ReceiptOcrProvider.Hints;
import ec.edu.bellini.sagab.modules.payments.dto.response.ReceiptAnalysisResponses.Analysis;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Repository
public class ReceiptAnalysisRepository {
    public record Work(Analysis analysis,Long idEstudiante,String clave,String mime) {}
    private final JdbcTemplate jdbc;
    public ReceiptAnalysisRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public void encolar(Long pago,boolean configured) {
        jdbc.update("INSERT INTO sagab.fin_analisis_comprobante(id_pago,estado) VALUES(?,?) ON CONFLICT(id_pago) DO NOTHING",pago,configured?"PENDIENTE":"NO_CONFIGURADO");
    }
    public Optional<Work> consultar(Long pago,boolean lock) {
        return jdbc.query("""
            SELECT a.*,o.id_estudiante,p.comprobante_url,p.comprobante_mime_type FROM sagab.fin_analisis_comprobante a
            JOIN sagab.pago p USING(id_pago) JOIN sagab.obligacion_pago o USING(id_obligacion)
            WHERE a.id_pago=?
            """+(lock?" FOR UPDATE OF a SKIP LOCKED":""),(r,n)->new Work(new Analysis(r.getLong("id_pago"),r.getString("estado"),r.getInt("intentos"),
                r.getBigDecimal("importe_sugerido"),r.getObject("fecha_sugerida",LocalDate.class),r.getString("referencia_sugerida"),r.getBigDecimal("confianza"),r.getString("ultimo_error_codigo")),
                r.getLong("id_estudiante"),r.getString("comprobante_url"),r.getString("comprobante_mime_type")),pago).stream().findFirst();
    }
    public List<Long> pendientes() { return jdbc.queryForList("SELECT id_pago FROM sagab.fin_analisis_comprobante WHERE estado IN ('PENDIENTE','ERROR') AND intentos<5 AND proximo_intento<=now() ORDER BY proximo_intento LIMIT 50",Long.class); }
    public void resultado(Long pago,Hints h) {
        jdbc.update("UPDATE sagab.fin_analisis_comprobante SET estado='ANALIZADO',intentos=intentos+1,importe_sugerido=?,fecha_sugerida=?,referencia_sugerida=?,confianza=?,ultimo_error_codigo=NULL,actualizado_en=now() WHERE id_pago=?",h.importe(),h.fecha(),h.referencia(),h.confianza(),pago);
    }
    public void fallo(Long pago) {
        jdbc.update("""
            UPDATE sagab.fin_analisis_comprobante SET estado=CASE WHEN intentos+1>=5 THEN 'AGOTADO' ELSE 'ERROR' END,
            intentos=LEAST(intentos+1,5),proximo_intento=now()+make_interval(secs=>LEAST(3600,60*power(2,intentos))::integer),
            ultimo_error_codigo='ERROR_PROVEEDOR',actualizado_en=now() WHERE id_pago=? AND estado IN ('PENDIENTE','ERROR')
            """,pago);
    }
    public void reintentar(Long pago) { jdbc.update("UPDATE sagab.fin_analisis_comprobante SET estado='PENDIENTE',intentos=0,proximo_intento=now(),ultimo_error_codigo=NULL WHERE id_pago=?",pago); }
}
