package ec.edu.bellini.sagab.modules.payments.repository;

import ec.edu.bellini.sagab.modules.payments.dto.response.PaymentAutomationResponses.JobStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public class PaymentJobsRepository {
    public record Work(String clave,String tipo,Long idPolitica) {}
    private final JdbcTemplate jdbc;
    public PaymentJobsRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public void programar() {
        jdbc.update("""
            INSERT INTO sagab.fin_trabajo(clave,tipo,id_politica)
            SELECT 'PENSION:'||id||':'||to_char(now() AT TIME ZONE 'America/Guayaquil','YYYY-MM'), 'PENSION',id
            FROM sagab.fin_politica_pension WHERE automatica
              AND date_trunc('month',now() AT TIME ZONE 'America/Guayaquil')::date BETWEEN mes_inicio AND mes_fin
            ON CONFLICT(clave) DO NOTHING
            """);
        jdbc.update("""
            INSERT INTO sagab.fin_trabajo(clave,tipo)
            VALUES('AVISOS:'||to_char(now() AT TIME ZONE 'America/Guayaquil','YYYY-MM-DD-HH24'),'AVISOS')
            ON CONFLICT(clave) DO NOTHING
            """);
    }
    public List<String> pendientes() {
        return jdbc.queryForList("SELECT clave FROM sagab.fin_trabajo WHERE estado IN ('PENDIENTE','ERROR') AND intentos<5 AND proximo_intento<=now() ORDER BY proximo_intento LIMIT 100",String.class);
    }
    public Optional<Work> bloquear(String clave) {
        return jdbc.query("""
            SELECT clave,tipo,id_politica FROM sagab.fin_trabajo WHERE clave=?
             AND estado IN ('PENDIENTE','ERROR') AND intentos<5 AND proximo_intento<=now()
             FOR UPDATE SKIP LOCKED
            """,(r,n)->new Work(r.getString("clave"),r.getString("tipo"),(Long)r.getObject("id_politica")),clave).stream().findFirst();
    }
    public void resuelto(String clave) {
        jdbc.update("UPDATE sagab.fin_trabajo SET estado='RESUELTO',intentos=intentos+1,ultimo_error_codigo=NULL,actualizado_en=now() WHERE clave=?",clave);
    }
    public void fallo(String clave) {
        jdbc.update("""
            UPDATE sagab.fin_trabajo SET estado=CASE WHEN intentos+1>=5 THEN 'AGOTADO' ELSE 'ERROR' END,
             intentos=LEAST(intentos+1,5),proximo_intento=now()+make_interval(secs=>LEAST(3600,60*power(2,intentos))::integer),
             ultimo_error_codigo='ERROR_PROCESAMIENTO',actualizado_en=now() WHERE clave=? AND estado IN ('PENDIENTE','ERROR')
            """,clave);
    }
    public List<JobStatus> estados() {
        return jdbc.query("SELECT clave,tipo,estado,intentos,ultimo_error_codigo FROM sagab.fin_trabajo WHERE estado<>'RESUELTO' ORDER BY actualizado_en DESC LIMIT 200",
            (r,n)->new JobStatus(r.getString("clave"),r.getString("tipo"),r.getString("estado"),r.getInt("intentos"),r.getString("ultimo_error_codigo")));
    }
    public void reintentar(String clave) {
        int changed=jdbc.update("UPDATE sagab.fin_trabajo SET estado='PENDIENTE',intentos=0,proximo_intento=now(),ultimo_error_codigo=NULL WHERE clave=? AND estado IN ('ERROR','AGOTADO')",clave);
        if(changed==0)throw new IllegalArgumentException("El trabajo no admite reintento manual");
    }
}
