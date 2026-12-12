package ec.edu.bellini.sagab.modules.evaluations.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.*;

@Repository
public class EvaluationJobsRepository {
    private final JdbcTemplate jdbc;
    public EvaluationJobsRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public List<Long> intentosVencidos() {
        return jdbc.queryForList("""
            SELECT i.id_intento FROM sagab.evaluacion_intento i
            LEFT JOIN sagab.evaluacion_job j ON j.tipo='INTENTO' AND j.id_recurso=i.id_intento
            WHERE i.estado='EN_CURSO' AND i.vence_en<=now()
              AND (j.tipo IS NULL OR (j.intentos<5 AND j.proximo_intento<=now()))
            ORDER BY i.vence_en LIMIT 100
            """, Long.class);
    }
    public List<Long> participantesPorCerrar() {
        return jdbc.queryForList("""
            SELECT p.id_entrega FROM sagab.evaluacion_participante p
            JOIN sagab.evaluacion e USING(id_evaluacion) JOIN sagab.entrega_tarea t USING(id_entrega)
            LEFT JOIN sagab.evaluacion_job j ON j.tipo='PARTICIPANTE' AND j.id_recurso=p.id_entrega
            WHERE e.cierre<=now() AND (p.finalizado_en IS NULL OR (t.nota IS NULL
              AND (e.publicacion_resultados<>'MANUAL' OR e.resultados_publicados)
              AND EXISTS(SELECT 1 FROM sagab.evaluacion_intento i WHERE i.id_entrega=p.id_entrega AND i.estado='CORREGIDO')
              AND NOT EXISTS(SELECT 1 FROM sagab.evaluacion_intento i WHERE i.id_entrega=p.id_entrega AND i.estado<>'CORREGIDO')))
              AND (j.tipo IS NULL OR (j.intentos<5 AND j.proximo_intento<=now()))
            ORDER BY p.id_entrega LIMIT 100
            """,Long.class);
    }
    public void fallo(String tipo, Long id, String codigo) {
        jdbc.update("""
            INSERT INTO sagab.evaluacion_job(tipo,id_recurso,estado,intentos,proximo_intento,ultimo_error_codigo)
            VALUES(?,?,'ERROR',1,now()+interval '30 seconds',?)
            ON CONFLICT(tipo,id_recurso) DO UPDATE SET intentos=LEAST(evaluacion_job.intentos+1,5),
              estado=CASE WHEN evaluacion_job.intentos+1>=5 THEN 'AGOTADO' ELSE 'ERROR' END,
              proximo_intento=now()+make_interval(secs=>LEAST(3600,30*power(2,evaluacion_job.intentos))::integer),
              ultimo_error_codigo=excluded.ultimo_error_codigo,actualizado_en=now()
            """,tipo,id,codigo);
    }
    public void resuelto(String tipo, Long id) {
        jdbc.update("UPDATE sagab.evaluacion_job SET estado='RESUELTO',ultimo_error_codigo=NULL,actualizado_en=now() WHERE tipo=? AND id_recurso=?",tipo,id);
    }
    public List<Map<String,Object>> estados() {
        return jdbc.queryForList("SELECT tipo,id_recurso,estado,intentos,proximo_intento,ultimo_error_codigo FROM sagab.evaluacion_job WHERE estado<>'RESUELTO' ORDER BY actualizado_en DESC LIMIT 200");
    }
    public void reintentar(String tipo, Long id) {
        jdbc.update("UPDATE sagab.evaluacion_job SET estado='ERROR',intentos=0,proximo_intento=now(),ultimo_error_codigo=NULL WHERE tipo=? AND id_recurso=?",tipo,id);
    }
    public void programarRecordatorios() {
        jdbc.update("""
            INSERT INTO sagab.recordatorio_evaluacion(id_evaluacion,id_destinatario,tipo,proximo_intento)
            SELECT e.id_evaluacion,u.id_usuario,t.tipo,GREATEST(now(),
              CASE WHEN t.tipo='APERTURA' THEN e.apertura-interval '15 minutes' ELSE e.cierre-interval '30 minutes' END)
            FROM sagab.evaluacion e JOIN sagab.entrega_tarea en ON en.id_tarea=e.id_tarea
            JOIN sagab.estudiante s USING(id_estudiante) JOIN sagab.usuario u ON u.id_usuario=s.id_usuario
            CROSS JOIN (VALUES('APERTURA'),('CIERRE')) t(tipo)
            WHERE e.estado='PUBLICADA' AND e.cierre>now() AND s.activo AND u.estado='ACTIVO'
            ON CONFLICT(id_evaluacion,id_destinatario,tipo) DO NOTHING
            """);
    }
    public List<Long> recordatoriosPendientes() {
        return jdbc.queryForList("SELECT id FROM sagab.recordatorio_evaluacion WHERE estado IN ('PENDIENTE','ERROR') AND intentos<5 AND proximo_intento<=now() ORDER BY proximo_intento LIMIT 100",Long.class);
    }
    public record Aviso(long id, long destinatario, String tipo, String titulo, boolean vigente) {}
    public Optional<Aviso> aviso(Long id) {
        return jdbc.query("""
            SELECT r.id,r.id_destinatario,r.tipo,e.titulo,(e.cierre>now() AND s.activo AND u.estado='ACTIVO'
              AND s.id_paralelo=a.id_paralelo AND en.nota IS NULL AND p.finalizado_en IS NULL) AS vigente
            FROM sagab.recordatorio_evaluacion r JOIN sagab.evaluacion e USING(id_evaluacion)
            JOIN sagab.asignacion_docente a USING(id_asignacion) JOIN sagab.usuario u ON u.id_usuario=r.id_destinatario
            JOIN sagab.estudiante s ON s.id_usuario=u.id_usuario
            JOIN sagab.entrega_tarea en ON en.id_estudiante=s.id_estudiante AND en.id_tarea=e.id_tarea
            LEFT JOIN sagab.evaluacion_participante p ON p.id_entrega=en.id_entrega
            WHERE r.id=? AND r.estado IN ('PENDIENTE','ERROR') AND r.intentos<5 AND r.proximo_intento<=now()
            FOR UPDATE OF r SKIP LOCKED
            """,(rs,n)->new Aviso(rs.getLong("id"),rs.getLong("id_destinatario"),rs.getString("tipo"),rs.getString("titulo"),rs.getBoolean("vigente")),id).stream().findFirst();
    }
    public void finalizarAviso(Long id, boolean enviado) {
        jdbc.update("UPDATE sagab.recordatorio_evaluacion SET estado=?,intentos=intentos+1 WHERE id=?",enviado?"ENVIADO":"CANCELADO",id);
    }
    public void falloAviso(Long id) {
        jdbc.update("""
            UPDATE sagab.recordatorio_evaluacion SET intentos=intentos+1,
              estado=CASE WHEN intentos+1>=5 THEN 'AGOTADO' ELSE 'ERROR' END,ultimo_error_codigo='ERROR_ENVIO',
              proximo_intento=now()+make_interval(secs=>LEAST(3600,30*power(2,intentos))::integer)
            WHERE id=? AND estado IN ('PENDIENTE','ERROR')
            """,id);
    }
}
