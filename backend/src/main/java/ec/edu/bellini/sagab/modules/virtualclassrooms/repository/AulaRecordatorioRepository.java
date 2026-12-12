package ec.edu.bellini.sagab.modules.virtualclassrooms.repository;
import ec.edu.bellini.sagab.modules.virtualclassrooms.entity.ClaseVirtual;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Map;
@Repository
public class AulaRecordatorioRepository {
    private final JdbcTemplate jdbc;
    public AulaRecordatorioRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public void programar(ClaseVirtual clase) {
        cancelar(clase.getId());
        jdbc.update("""
                INSERT INTO sagab.recordatorio_clase_virtual
                  (id_clase,id_destinatario,version_clase,proximo_intento)
                SELECT ?,u.id_usuario,?,GREATEST(now(),CAST(? AS timestamptz)-interval '15 minutes')
                FROM sagab.usuario u
                WHERE u.estado='ACTIVO' AND u.eliminada_en IS NULL AND (
                  u.id_usuario IN (SELECT e.id_usuario FROM sagab.estudiante e
                    WHERE e.id_paralelo=? AND e.activo AND e.id_usuario IS NOT NULL)
                  OR u.id_usuario=(SELECT d.id_usuario FROM sagab.docente d WHERE d.id_docente=?))
                ON CONFLICT (id_clase,id_destinatario,version_clase) DO NOTHING
                """,clase.getId(),clase.getVersion(),clase.getInicio(),
                clase.getAsignacion().getParalelo().getId(),clase.getAsignacion().getDocente().getId());
    }
    public void cancelar(Long idClase) {
        jdbc.update("""
                UPDATE sagab.recordatorio_clase_virtual SET estado='CANCELADO'
                WHERE id_clase=? AND estado IN ('PENDIENTE','ERROR','AGOTADO')
                """, idClase);
    }
    public void reintentar(Long idClase, long version) {
        jdbc.update("""
            UPDATE sagab.recordatorio_clase_virtual SET estado='PENDIENTE',intentos=0,
             proximo_intento=now(),ultimo_error_codigo=NULL
            WHERE id_clase=? AND version_clase=? AND estado IN ('ERROR','AGOTADO')
            """,idClase,version);
    }
    public List<Long> pendientes() {
        return jdbc.queryForList("""
                SELECT id_recordatorio FROM sagab.recordatorio_clase_virtual
                WHERE estado IN ('PENDIENTE','ERROR') AND proximo_intento<=now() AND intentos<5
                ORDER BY proximo_intento LIMIT 100
                """, Long.class);
    }
    public void registrarFallo(Long id) {
        jdbc.update("""
                        UPDATE sagab.recordatorio_clase_virtual
                        SET intentos=intentos+1,estado=CASE WHEN intentos+1>=5 THEN 'AGOTADO' ELSE 'ERROR' END,
                          ultimo_error_codigo='ERROR_ENVIO',
                          proximo_intento=now()+make_interval(secs => LEAST(3600,60*power(2,intentos))::integer)
                        WHERE id_recordatorio=? AND estado IN ('PENDIENTE','ERROR')
                        """,id);
    }
    public List<Map<String,Object>> trabajo(Long id) {
        return jdbc.queryForList("""
                SELECT r.id_destinatario,c.id_asignacion,c.inicio,c.fin,c.estado AS estado_clase,
                  r.estado,r.proximo_intento,CAST(u.estado AS text) AS estado_usuario,u.eliminada_en,
                  a.id_paralelo,d.id_usuario AS usuario_docente,c.titulo
                FROM sagab.recordatorio_clase_virtual r JOIN sagab.clase_virtual c USING(id_clase)
                JOIN sagab.usuario u ON u.id_usuario=r.id_destinatario
                JOIN sagab.asignacion_docente a ON a.id_asignacion=c.id_asignacion
                JOIN sagab.docente d ON d.id_docente=a.id_docente
                WHERE r.id_recordatorio=? AND r.estado IN ('PENDIENTE','ERROR')
                  AND r.proximo_intento<=now() AND r.intentos<5 FOR UPDATE OF r SKIP LOCKED
                """,id);
    }
    public boolean estudianteDelCurso(Long destinatario, Object paralelo) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS(SELECT 1 FROM sagab.estudiante
                      WHERE id_usuario=? AND id_paralelo=? AND activo)
                    """,Boolean.class,destinatario,paralelo));
    }
    public void cancelarTrabajo(Long id) {
        jdbc.update("UPDATE sagab.recordatorio_clase_virtual SET estado='CANCELADO' WHERE id_recordatorio=?",id);
    }
    public void enviado(Long id) {
        jdbc.update("""
                UPDATE sagab.recordatorio_clase_virtual
                SET estado='ENVIADO',enviado_en=now(),intentos=intentos+1,ultimo_error_codigo=NULL
                WHERE id_recordatorio=?
                """,id);
    }
}
