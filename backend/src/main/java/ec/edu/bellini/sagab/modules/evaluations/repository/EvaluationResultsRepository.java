package ec.edu.bellini.sagab.modules.evaluations.repository;

import ec.edu.bellini.sagab.modules.evaluations.dto.response.EvaluationResponses.EstadisticaPregunta;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.EvaluationResponses.Resultado;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.ResultadosPaginaResponse.Totales;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;

@Repository
public class EvaluationResultsRepository {
    private final JdbcClient jdbc;

    public EvaluationResultsRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    private static final String FILTROS = """
            FROM sagab.evaluacion e
            JOIN sagab.entrega_tarea t ON t.id_tarea = e.id_tarea
            JOIN sagab.estudiante s ON s.id_estudiante = t.id_estudiante
            LEFT JOIN LATERAL (
                SELECT i.estado, i.id_intento, i.iniciado_en, i.entregado_en
                FROM sagab.evaluacion_intento i
                WHERE i.id_entrega = t.id_entrega AND i.id_evaluacion = e.id_evaluacion
                ORDER BY i.numero DESC LIMIT 1
            ) ultimo ON true
            WHERE e.id_evaluacion = :id AND strpos(lower(concat_ws(' ', s.apellidos, s.nombres)), lower(:q)) > 0
              AND (:estado = '' OR coalesce(ultimo.estado, 'PENDIENTE') = :estado)
            """;

    public long contar(long id, String q, String estado) {
        return jdbc.sql("SELECT count(*) " + FILTROS).param("id", id).param("q", q)
                .param("estado", estado).query(Long.class).single();
    }

    public List<Resultado> filas(long id, String q, String estado, Integer limite, long inicio) {
        return jdbc.sql("""
                WITH pagina AS (
                    SELECT t.id_entrega, s.id_estudiante, concat_ws(' ', s.apellidos, s.nombres) AS estudiante,
                           coalesce(ultimo.estado, 'PENDIENTE') AS estado, ultimo.id_intento,
                           ultimo.iniciado_en, ultimo.entregado_en, t.nota
                """ + FILTROS + """
                    ORDER BY estudiante, s.id_estudiante LIMIT :limite OFFSET :inicio
                )
                SELECT p.*, a.ids, a.pendientes FROM pagina p
                CROSS JOIN LATERAL (
                    SELECT array_agg(i.id_intento ORDER BY i.numero) AS ids,
                           coalesce(sum(jsonb_array_length(i.pendientes)), 0) AS pendientes
                    FROM sagab.evaluacion_intento i WHERE i.id_entrega = p.id_entrega AND i.id_evaluacion = :id
                ) a ORDER BY p.estudiante, p.id_estudiante
                """).param("id", id).param("q", q).param("estado", estado).param("limite", limite, java.sql.Types.INTEGER)
                .param("inicio", inicio).query(EvaluationResultsRepository::resultado).list();
    }

    private static Resultado resultado(ResultSet rs, int fila) throws SQLException {
        var intentos = rs.getArray("ids");
        List<Long> ids = intentos == null ? List.of() : List.of((Long[]) intentos.getArray());
        var inicio = rs.getObject("iniciado_en", OffsetDateTime.class);
        var fin = rs.getObject("entregado_en", OffsetDateTime.class);
        return new Resultado(rs.getLong("id_estudiante"), rs.getString("estudiante"), rs.getString("estado"),
                ids.size(), rs.getObject("id_intento", Long.class), inicio, fin,
                fin == null ? null : java.time.Duration.between(inicio, fin).getSeconds(),
                rs.getBigDecimal("nota"), rs.getInt("pendientes"), ids);
    }

    public Totales totales(long id) {
        return jdbc.sql("""
                SELECT count(*) AS estudiantes, round(avg(t.nota), 2) AS promedio,
                       count(*) FILTER (WHERE t.nota < 4) AS bajas,
                       count(*) FILTER (WHERE t.nota >= 4 AND t.nota < 7) AS medias,
                       count(*) FILTER (WHERE t.nota >= 7) AS altas,
                       (SELECT coalesce(sum(jsonb_array_length(i.pendientes)), 0)
                        FROM sagab.evaluacion_intento i WHERE i.id_evaluacion = :id) AS pendientes
                FROM sagab.entrega_tarea t JOIN sagab.evaluacion e ON e.id_tarea = t.id_tarea
                WHERE e.id_evaluacion = :id
                """).param("id", id).query((rs, fila) -> {
                    var rangos = new LinkedHashMap<String, Long>();
                    rangos.put("1–3.99", rs.getLong("bajas"));
                    rangos.put("4–6.99", rs.getLong("medias"));
                    rangos.put("7–10", rs.getLong("altas"));
                    return new Totales(rs.getLong("estudiantes"), rs.getLong("pendientes"), rs.getBigDecimal("promedio"), rangos);
                }).single();
    }

    public List<EstadisticaPregunta> preguntas(long id) {
        return jdbc.sql("""
                WITH puntos AS (
                    SELECT p.key AS pregunta, p.value::numeric AS valor
                    FROM sagab.evaluacion_intento i CROSS JOIN LATERAL jsonb_each_text(i.puntos) p
                    WHERE i.id_evaluacion = :id
                )
                SELECT q.item->>'id' AS "idPregunta", q.item->>'enunciado' AS enunciado,
                       count(p.valor) AS corregidas, count(p.valor) FILTER (WHERE p.valor < (q.item->>'puntos')::numeric) AS falladas
                FROM sagab.evaluacion e CROSS JOIN LATERAL jsonb_array_elements(e.preguntas) WITH ORDINALITY q(item, orden)
                LEFT JOIN puntos p ON p.pregunta = q.item->>'id'
                WHERE e.id_evaluacion = :id AND e.id_tarea IS NOT NULL
                GROUP BY q.orden, q.item ORDER BY q.orden
                """).param("id", id).query(EstadisticaPregunta.class).list();
    }
}
