package ec.edu.bellini.sagab.modules.audit.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Map;

@Repository
public class AuditoriaRepository {
    private final JdbcTemplate jdbc;
    public AuditoriaRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Map<String, Object>> cambios(String tabla, String usuario, int pagina, int tamano) {
        int limite = Math.min(Math.max(tamano, 1), 200);
        return jdbc.queryForList("""
                SELECT id_registro, ejecutado_en, usuario_app, operacion::text,
                       tabla, id_fila, columnas_modificadas,
                       CASE WHEN datos_antes IS NULL THEN NULL
                            WHEN tabla = 'usuario' THEN (datos_antes - 'hash_password' - 'cedula')::text
                            ELSE datos_antes::text END AS datos_antes,
                       CASE WHEN datos_despues IS NULL THEN NULL
                            WHEN tabla = 'usuario' THEN (datos_despues - 'hash_password' - 'cedula')::text
                            ELSE datos_despues::text END AS datos_despues,
                       ip_cliente::text
                FROM auditoria.registro_cambio
                WHERE (?::text IS NULL OR tabla = ?)
                  AND (?::text IS NULL OR usuario_app = ?)
                ORDER BY ejecutado_en DESC
                LIMIT ? OFFSET ?
                """, tabla, tabla, usuario, usuario, limite, pagina * limite);
    }

    public List<Map<String, Object>> eventos(int pagina, int tamano) {
        int limite = Math.min(Math.max(tamano, 1), 200);
        return jdbc.queryForList("""
                SELECT id_evento, ejecutado_en, operacion::text, usuario_app,
                       detalle, ip_cliente::text, user_agent
                FROM auditoria.evento_seguridad
                ORDER BY ejecutado_en DESC
                LIMIT ? OFFSET ?
                """, limite, pagina * limite);
    }

    public List<Map<String, Object>> historialFila(String tabla, String idFila) {
        return jdbc.queryForList("""
                SELECT ejecutado_en, usuario_app, operacion::text,
                       columnas_modificadas,
                       CASE WHEN datos_antes IS NULL THEN NULL
                            WHEN tabla = 'usuario' THEN (datos_antes - 'hash_password' - 'cedula')::text
                            ELSE datos_antes::text END AS datos_antes,
                       CASE WHEN datos_despues IS NULL THEN NULL
                            WHEN tabla = 'usuario' THEN (datos_despues - 'hash_password' - 'cedula')::text
                            ELSE datos_despues::text END AS datos_despues
                FROM auditoria.registro_cambio
                WHERE tabla = ? AND id_fila = ?
                ORDER BY ejecutado_en
                """, tabla, idFila);
    }
}
