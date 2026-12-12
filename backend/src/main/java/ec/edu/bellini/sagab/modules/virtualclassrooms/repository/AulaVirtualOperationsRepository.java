package ec.edu.bellini.sagab.modules.virtualclassrooms.repository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.*;
@Repository
public class AulaVirtualOperationsRepository {
    private final JdbcTemplate jdbc;
    public AulaVirtualOperationsRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public record Resumen(long ingresos, String recordatorio) {}
    public void registrarIngreso(Long id, Long idUsuario) {
        jdbc.update("""
                INSERT INTO sagab.ingreso_clase_virtual (id_clase,id_usuario,primer_ingreso,ultimo_ingreso,solicitudes)
                VALUES (?,?,now(),now(),1)
                ON CONFLICT (id_clase,id_usuario) DO UPDATE
                SET ultimo_ingreso=now(),solicitudes=ingreso_clase_virtual.solicitudes+1
                """, id, idUsuario);
    }
    public Map<Long, Resumen> resumen(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        Map<Long, Resumen> resultado = new HashMap<>();
        jdbc.query(con -> {
            var statement = con.prepareStatement("""
                    SELECT c.id_clase,
                      (SELECT count(*) FROM sagab.ingreso_clase_virtual i WHERE i.id_clase=c.id_clase) AS ingresos,
                      CASE WHEN EXISTS (SELECT 1 FROM sagab.recordatorio_clase_virtual r WHERE r.id_clase=c.id_clase
                        AND r.estado IN ('ERROR','AGOTADO')) THEN 'ERROR'
                      WHEN EXISTS (SELECT 1 FROM sagab.recordatorio_clase_virtual r WHERE r.id_clase=c.id_clase
                        AND r.estado='PENDIENTE') THEN 'PENDIENTE'
                      WHEN c.estado='CANCELADA' THEN 'CANCELADO' ELSE 'ENVIADO' END AS recordatorio
                    FROM sagab.clase_virtual c WHERE c.id_clase=ANY(?)
                    """);
            statement.setArray(1,con.createArrayOf("bigint",ids.toArray())); return statement;
        }, (org.springframework.jdbc.core.RowCallbackHandler) rs -> resultado.put(rs.getLong("id_clase"),
                new Resumen(rs.getLong("ingresos"), rs.getString("recordatorio"))));
        return resultado;
    }

}
