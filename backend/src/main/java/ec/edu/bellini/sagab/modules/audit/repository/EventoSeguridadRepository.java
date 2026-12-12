package ec.edu.bellini.sagab.modules.audit.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class EventoSeguridadRepository {
    private final JdbcTemplate jdbc;
    public EventoSeguridadRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public void insertar(String operacion, String usuario, String detalle, String ip, String agente) {
        jdbc.update("""
                INSERT INTO auditoria.evento_seguridad
                    (operacion, usuario_app, detalle, ip_cliente, user_agent)
                VALUES (?::auditoria.tipo_operacion, ?, ?, ?::inet, ?)
                """, operacion, usuario, detalle, ip, agente);
    }
}
