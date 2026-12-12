package ec.edu.bellini.sagab.modules.payments.repository;

import ec.edu.bellini.sagab.modules.payments.dto.PaymentAutomationDtos.*;
import ec.edu.bellini.sagab.modules.payments.dto.request.PaymentAutomationRequests.*;
import ec.edu.bellini.sagab.modules.payments.dto.response.PaymentAutomationResponses.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** SQL parametrizado del módulo financiero; no recibe cuerpos HTTP ni credenciales bancarias. */
@Repository
public class PaymentAutomationRepository {
    private final JdbcTemplate jdbc;
    public PaymentAutomationRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    private static final String POLICY_SELECT = """
            SELECT c.*, r.nombre AS rubro, p.anio_lectivo AS periodo
            FROM sagab.fin_politica_pension c JOIN sagab.rubro r ON r.id_rubro=c.id_rubro
            JOIN sagab.periodo_academico p ON p.id_periodo=c.id_periodo
            """;
    private static final RowMapper<Policy> POLICY = (r,n) -> new Policy(r.getLong("id"),r.getInt("id_periodo"),
            r.getInt("id_rubro"),r.getString("rubro"),r.getString("periodo"),r.getBigDecimal("valor_base"),
            r.getDate("mes_inicio").toLocalDate(),r.getDate("mes_fin").toLocalDate(),r.getInt("dia_vencimiento"),
            r.getInt("dias_recordatorio"),r.getBoolean("automatica"));
    public long actor(String email) {
        return Objects.requireNonNull(jdbc.queryForObject("SELECT id_usuario FROM sagab.usuario WHERE email=?",Long.class,email));
    }
    public List<Policy> policies() { return jdbc.query(POLICY_SELECT+" ORDER BY c.id DESC", POLICY); }
    public Optional<Policy> policy(long id, boolean lock) {
        return jdbc.query(POLICY_SELECT+" WHERE c.id=?"+(lock ? " FOR UPDATE OF c" : ""), POLICY,id).stream().findFirst();
    }
    public Optional<Long> policyForRubro(int idRubro) {
        return jdbc.query("SELECT id FROM sagab.fin_politica_pension WHERE id_rubro=?",(r,n)->r.getLong(1),idRubro).stream().findFirst();
    }
    public boolean validPolicyContext(PolicyRequest r) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sagab.periodo_academico p JOIN sagab.rubro r
                  ON r.anio_lectivo=p.anio_lectivo WHERE p.id_periodo=? AND r.id_rubro=?
                  AND r.tipo='PENSION' AND ?::date >= date_trunc('month',p.fecha_inicio)::date
                  AND ?::date <= date_trunc('month',p.fecha_fin)::date)
                """,Boolean.class,r.idPeriodo(),r.idRubro(),r.mesInicio(),r.mesFin()));
    }
    public Policy savePolicy(PolicyRequest r, long actor) {
        long id;
        if (r.id()==null) {
            id = Objects.requireNonNull(jdbc.queryForObject("""
                    INSERT INTO sagab.fin_politica_pension(id_periodo,id_rubro,valor_base,mes_inicio,mes_fin,
                        dia_vencimiento,dias_recordatorio,automatica,creado_por)
                    VALUES(?,?,?,?,?,?,?,?,?) RETURNING id
                    """,Long.class,r.idPeriodo(),r.idRubro(),r.valorBase(),r.mesInicio(),r.mesFin(),
                    r.diaVencimiento(),r.diasRecordatorio(),r.automatica(),actor));
        } else {
            id=r.id();
            int count=jdbc.update("""
                    UPDATE sagab.fin_politica_pension SET valor_base=?,mes_inicio=?,mes_fin=?,dia_vencimiento=?,
                        dias_recordatorio=?,automatica=?,actualizado_en=now()
                    WHERE id=? AND id_periodo=? AND id_rubro=?
                    """,r.valorBase(),r.mesInicio(),r.mesFin(),r.diaVencimiento(),r.diasRecordatorio(),r.automatica(),
                    id,r.idPeriodo(),r.idRubro());
            if(count!=1) throw new IllegalArgumentException("La política no existe o sus referencias cambiaron.");
        }
        return policy(id,false).orElseThrow();
    }
    public List<Benefit> benefits(long idPolicy) {
        return jdbc.query("""
                SELECT b.*,e.codigo AS estudiante FROM sagab.fin_beneficio b
                  JOIN sagab.estudiante e ON e.id_estudiante=b.id_estudiante WHERE b.id_politica=? ORDER BY b.id
                """,(r,n)->new Benefit(r.getLong("id"),r.getLong("id_politica"),r.getLong("id_estudiante"),
                r.getString("estudiante"),r.getString("categoria"),r.getString("tipo"),r.getBigDecimal("valor"),
                r.getDate("mes_inicio").toLocalDate(),r.getDate("mes_fin").toLocalDate()),idPolicy);
    }
    public boolean studentInPolicy(long student, long policy) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sagab.estudiante e JOIN sagab.paralelo p USING(id_paralelo)
                  JOIN sagab.periodo_academico pa ON pa.anio_lectivo=p.anio_lectivo
                  JOIN sagab.fin_politica_pension c ON c.id_periodo=pa.id_periodo
                  WHERE e.id_estudiante=? AND c.id=? AND e.activo)
                """,Boolean.class,student,policy));
    }
    public void saveBenefit(BenefitRequest r,long actor) {
        jdbc.update("""
                INSERT INTO sagab.fin_beneficio(id_politica,id_estudiante,categoria,tipo,valor,mes_inicio,mes_fin,autorizado_por)
                VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(id_politica,id_estudiante) DO UPDATE
                SET categoria=excluded.categoria,tipo=excluded.tipo,valor=excluded.valor,mes_inicio=excluded.mes_inicio,
                    mes_fin=excluded.mes_fin,autorizado_por=excluded.autorizado_por,actualizado_en=now()
                """,r.idPolitica(),r.idEstudiante(),r.categoria(),r.tipo(),r.valor(),r.mesInicio(),r.mesFin(),actor);
    }
    public List<Long> generate(Policy p,LocalDate month,Long student) {
        LocalDate due=month.withDayOfMonth(Math.min(p.diaVencimiento(),month.lengthOfMonth()));
        return jdbc.query("""
                INSERT INTO sagab.obligacion_pago(id_estudiante,id_rubro,mes,valor,fecha_vencimiento,estado,
                     id_politica_pension,valor_base_generado,descuento_generado)
                SELECT e.id_estudiante,?, ?,v.neto,?,CASE WHEN v.neto=0 THEN 'PAGADO'::sagab.estado_pago
                     WHEN ?::date < current_date THEN 'VENCIDO'::sagab.estado_pago ELSE 'PENDIENTE'::sagab.estado_pago END,
                     ?,?,? - v.neto
                FROM sagab.estudiante e JOIN sagab.paralelo pa ON pa.id_paralelo=e.id_paralelo
                LEFT JOIN sagab.fin_beneficio b ON b.id_estudiante=e.id_estudiante AND b.id_politica=?
                     AND ?::date BETWEEN b.mes_inicio AND b.mes_fin
                CROSS JOIN LATERAL (SELECT round(greatest(?::numeric - CASE WHEN b.tipo='PORCENTAJE'
                    THEN ?::numeric*b.valor/100 ELSE coalesce(b.valor,0) END,0),2) AS neto) v
                WHERE e.activo AND pa.anio_lectivo=? AND e.creado_en::date <= ?::date
                     AND (?::bigint IS NULL OR e.id_estudiante=?)
                ON CONFLICT(id_estudiante,id_rubro,mes) DO NOTHING RETURNING id_obligacion
                """,(r,n)->r.getLong(1),p.idRubro(),month,due,due,p.id(),p.valorBase(),p.valorBase(),p.id(),month,
                p.valorBase(),p.valorBase(),p.periodo(),month.withDayOfMonth(month.lengthOfMonth()),student,student);
    }
    public void lockImport(String alias) {
        jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?,0))",Object.class,"sagab:banco:"+alias);
    }
    public long importBatch(String alias,String hash,long actor) {
        jdbc.update("""
                INSERT INTO sagab.fin_importacion_bancaria(alias_cuenta,hash_archivo,importado_por)
                VALUES(?,?,?) ON CONFLICT(alias_cuenta,hash_archivo) DO NOTHING
                """,alias,hash,actor);
        return Objects.requireNonNull(jdbc.queryForObject("SELECT id FROM sagab.fin_importacion_bancaria WHERE alias_cuenta=? AND hash_archivo=?",Long.class,alias,hash));
    }
    public boolean addMovement(long batch,String alias,BankRow r) {
        int count=jdbc.update("""
                INSERT INTO sagab.fin_movimiento_bancario(id_importacion,alias_cuenta,identificador,fecha,valor,moneda,referencia,codigo_estudiante)
                VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(alias_cuenta,identificador) DO NOTHING
                """,batch,alias,r.identificador(),r.fecha(),r.valor(),r.moneda(),r.referencia(),r.codigoEstudiante());
        if(count==0) {
            boolean same=Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT fecha=? AND valor=? AND moneda=? AND referencia=?
                     AND codigo_estudiante IS NOT DISTINCT FROM ? FROM sagab.fin_movimiento_bancario
                    WHERE alias_cuenta=? AND identificador=?
                    """,Boolean.class,r.fecha(),r.valor(),r.moneda(),r.referencia(),r.codigoEstudiante(),alias,r.identificador()));
            if(!same) throw new IllegalArgumentException("Identificador bancario repetido con datos distintos. Revise el archivo.");
        }
        return count==1;
    }
    private static final String MOVEMENT_SELECT="""
            SELECT m.*,p.id_pago,p.id_obligacion FROM sagab.fin_movimiento_bancario m
              LEFT JOIN sagab.pago p ON p.id_movimiento_bancario=m.id
            """;
    private static final RowMapper<Movement> MOVEMENT=(r,n)->new Movement(r.getLong("id"),r.getString("alias_cuenta"),
            r.getString("identificador"),r.getDate("fecha").toLocalDate(),r.getBigDecimal("valor"),r.getString("moneda"),
            r.getString("referencia"),r.getString("codigo_estudiante"),r.getString("estado"),
            r.getObject("id_pago",Long.class),r.getObject("id_obligacion",Long.class),List.of());
    public List<Movement> movements() { return jdbc.query(MOVEMENT_SELECT+" ORDER BY m.fecha DESC,m.id DESC LIMIT 200",MOVEMENT); }
    public Optional<Movement> movement(long id,boolean lock) {
        // El JOIN leído antes de esperar el lock puede conservar un snapshot sin el pago
        // que acaba de conciliar otra transacción. Primero bloquear solo m y luego releer.
        if(lock && jdbc.queryForList("SELECT id FROM sagab.fin_movimiento_bancario WHERE id=? FOR UPDATE",Long.class,id).isEmpty())return Optional.empty();
        return jdbc.query(MOVEMENT_SELECT+" WHERE m.id=?",MOVEMENT,id).stream().findFirst();
    }
    public Map<Long,List<Suggestion>> suggestions(List<Long> ids) {
        if(ids.isEmpty())return Map.of();
        Map<Long,List<Suggestion>> result=new HashMap<>();
        jdbc.query(connection->{
            var statement=connection.prepareStatement("""
                SELECT m.id AS movimiento,s.* FROM sagab.fin_movimiento_bancario m
                CROSS JOIN LATERAL (
                    SELECT o.id_obligacion,e.codigo AS estudiante,r.nombre AS rubro,o.mes,
                      greatest(o.valor-coalesce(pa.total,0),0) AS saldo,p.id_pago,
                      (p.numero_referencia=m.referencia) AS referencia_exacta
                    FROM sagab.obligacion_pago o JOIN sagab.estudiante e USING(id_estudiante)
                    JOIN sagab.rubro r USING(id_rubro)
                    LEFT JOIN (SELECT id_obligacion,sum(valor_pagado) AS total FROM sagab.pago
                        WHERE estado_revision='APROBADO' GROUP BY id_obligacion) pa USING(id_obligacion)
                    LEFT JOIN sagab.pago p ON p.id_obligacion=o.id_obligacion AND p.estado_revision='EN_REVISION'
                        AND p.valor_pagado=m.valor AND p.numero_referencia=m.referencia
                    WHERE o.estado IN ('PENDIENTE','VENCIDO')
                      AND greatest(o.valor-coalesce(pa.total,0),0)>=m.valor
                      AND (e.codigo=m.codigo_estudiante OR p.id_pago IS NOT NULL)
                    ORDER BY referencia_exacta DESC NULLS LAST,o.mes LIMIT 20
                ) s WHERE m.id=ANY(?) AND m.estado IN ('EN_REVISION','VALIDADO')
                """);
            statement.setArray(1,connection.createArrayOf("bigint",ids.toArray()));return statement;
        },(org.springframework.jdbc.core.RowCallbackHandler) r->result.computeIfAbsent(r.getLong("movimiento"),id->new ArrayList<>())
            .add(new Suggestion(r.getLong("id_obligacion"),r.getString("estudiante"),r.getString("rubro"),
                r.getDate("mes").toLocalDate(),r.getBigDecimal("saldo"),r.getObject("id_pago",Long.class),r.getBoolean("referencia_exacta"))));
        return result;
    }
    public void review(long id,String state,long actor,String observations) {
        jdbc.update("UPDATE sagab.fin_movimiento_bancario SET estado=?,revisado_por=?,revisado_en=now(),observaciones=? WHERE id=?",state,actor,observations,id);
    }
    public void reconciled(long id) { jdbc.update("UPDATE sagab.fin_movimiento_bancario SET estado='CONCILIADO' WHERE id=?",id); }
    public void transition(long payment,String from,String to,long actor) {
        jdbc.update("INSERT INTO sagab.fin_transicion_pago(id_pago,estado_anterior,estado_nuevo,responsable) VALUES(?,?,?,?)",payment,from,to,actor);
    }
    public void notifyFamily(String event,long obligation,String message) {
        jdbc.update("""
                WITH recipients AS (
                  SELECT e.id_usuario AS id,'ESTUDIANTE' AS rol FROM sagab.obligacion_pago o
                     JOIN sagab.estudiante e USING(id_estudiante) WHERE o.id_obligacion=?
                  UNION SELECT r.id_usuario,'REPRESENTANTE' FROM sagab.obligacion_pago o
                     JOIN sagab.estudiante e USING(id_estudiante) JOIN sagab.representante r USING(id_representante)
                     WHERE o.id_obligacion=?
                ), added AS (
                  INSERT INTO sagab.fin_evento_notificacion(evento,id_destinatario)
                  SELECT DISTINCT ?,r.id FROM recipients r JOIN sagab.fin_preferencia_notificacion p ON p.rol=r.rol
                  WHERE r.id IS NOT NULL AND p.activa ON CONFLICT DO NOTHING RETURNING id_destinatario
                ) INSERT INTO sagab.notificacion(id_destinatario,tipo,mensaje)
                  SELECT id_destinatario,'PAGO'::sagab.tipo_notificacion,? FROM added
                """,obligation,obligation,event,message);
    }
    public void notifyAdmins(String event,String message) {
        jdbc.update("""
                WITH added AS (
                  INSERT INTO sagab.fin_evento_notificacion(evento,id_destinatario)
                  SELECT DISTINCT ?,u.id_usuario FROM sagab.usuario u JOIN sagab.usuario_rol ur USING(id_usuario)
                   JOIN sagab.rol r USING(id_rol) JOIN sagab.fin_preferencia_notificacion p ON p.rol=r.codigo
                  WHERE u.estado='ACTIVO' AND r.codigo IN ('ADMIN','SUPER_ADMIN') AND p.activa
                  ON CONFLICT DO NOTHING RETURNING id_destinatario
                ) INSERT INTO sagab.notificacion(id_destinatario,tipo,mensaje)
                  SELECT id_destinatario,'PAGO'::sagab.tipo_notificacion,? FROM added
                """,event,message);
    }
    public List<Long> reminders(boolean overdue) {
        return jdbc.query("""
                SELECT o.id_obligacion FROM sagab.obligacion_pago o
                JOIN sagab.fin_politica_pension p ON p.id=o.id_politica_pension
                WHERE o.estado IN ('PENDIENTE','VENCIDO') AND p.automatica
                  AND ((? AND o.fecha_vencimiento<current_date) OR (NOT ? AND o.fecha_vencimiento=current_date+p.dias_recordatorio))
                ORDER BY o.id_obligacion LIMIT 5000
                """,(r,n)->r.getLong(1),overdue,overdue);
    }
    public PreferencesResponse preferences() {
        Map<String,Boolean> map=new HashMap<>();
        jdbc.query("SELECT rol,activa FROM sagab.fin_preferencia_notificacion",(org.springframework.jdbc.core.RowCallbackHandler)r->map.put(r.getString(1),r.getBoolean(2)));
        return new PreferencesResponse(map.getOrDefault("ESTUDIANTE",false),map.getOrDefault("REPRESENTANTE",false),map.getOrDefault("ADMIN",false),map.getOrDefault("SUPER_ADMIN",false));
    }
    public void preferences(PreferencesRequest r) {
        for(var entry:Map.of("ESTUDIANTE",r.estudiante(),"REPRESENTANTE",r.representante(),"ADMIN",r.admin(),"SUPER_ADMIN",r.superAdmin()).entrySet())
            jdbc.update("UPDATE sagab.fin_preferencia_notificacion SET activa=? WHERE rol=?",entry.getValue(),entry.getKey());
    }
    public Summary summary(LocalDate from,LocalDate until) {
        BigDecimal collected=jdbc.queryForObject("SELECT coalesce(sum(valor_pagado),0) FROM sagab.pago WHERE estado_revision='APROBADO' AND fecha_pago>=?::date AND fecha_pago<(?::date+1)",BigDecimal.class,from,until);
        return jdbc.queryForObject("""
                SELECT coalesce(sum(greatest(o.valor-coalesce(p.total,0),0)) FILTER(WHERE o.estado IN ('PENDIENTE','VENCIDO')),0) AS pendiente,
                  coalesce(sum(greatest(o.valor-coalesce(p.total,0),0)) FILTER(WHERE o.estado='VENCIDO'),0) AS vencido,
                  count(*) FILTER(WHERE o.estado='VENCIDO') AS vencidas,
                  (SELECT count(*) FROM sagab.pago WHERE estado_revision='EN_REVISION') AS revisiones,
                  (SELECT count(*) FROM sagab.fin_movimiento_bancario WHERE estado IN ('EN_REVISION','VALIDADO')) AS movimientos
                FROM sagab.obligacion_pago o LEFT JOIN (SELECT id_obligacion,sum(valor_pagado) AS total
                  FROM sagab.pago WHERE estado_revision='APROBADO' GROUP BY id_obligacion) p USING(id_obligacion)
                WHERE o.mes BETWEEN ? AND ?
                """,(r,n)->new Summary(collected,r.getBigDecimal("pendiente"),r.getBigDecimal("vencido"),r.getLong("revisiones"),
                r.getLong("movimientos"),r.getLong("vencidas")),from.withDayOfMonth(1),until.withDayOfMonth(1));
    }
    public Analytics analytics(LocalDate from,LocalDate until) {
        List<MonthlyTrend> months=jdbc.query("""
            WITH pagos AS (SELECT id_obligacion,sum(valor_pagado) total FROM sagab.pago
              WHERE estado_revision='APROBADO' GROUP BY id_obligacion),
            cargos AS (SELECT o.mes,sum(o.valor) emitido,
              sum(greatest(o.valor-coalesce(p.total,0),0)) pendiente,count(*) obligaciones,
              count(*) FILTER(WHERE o.estado='VENCIDO') vencidas
              FROM sagab.obligacion_pago o LEFT JOIN pagos p USING(id_obligacion)
              WHERE o.estado<>'ANULADO' GROUP BY o.mes),
            ingresos AS (SELECT date_trunc('month',fecha_pago AT TIME ZONE 'America/Guayaquil')::date mes,
              sum(valor_pagado) recaudado FROM sagab.pago WHERE estado_revision='APROBADO'
              AND (fecha_pago AT TIME ZONE 'America/Guayaquil')::date BETWEEN ? AND ? GROUP BY 1)
            SELECT m.mes::date,coalesce(i.recaudado,0) recaudado,coalesce(c.emitido,0) emitido,
              coalesce(c.pendiente,0) pendiente,coalesce(c.obligaciones,0) obligaciones,coalesce(c.vencidas,0) vencidas
            FROM generate_series(?::date,?::date,interval '1 month') m(mes)
            LEFT JOIN cargos c ON c.mes=m.mes::date LEFT JOIN ingresos i ON i.mes=m.mes::date ORDER BY m.mes
            """,(r,n)->new MonthlyTrend(r.getObject("mes",LocalDate.class),r.getBigDecimal("recaudado"),r.getBigDecimal("emitido"),r.getBigDecimal("pendiente"),r.getLong("obligaciones"),r.getLong("vencidas")),
                from,until,from.withDayOfMonth(1),until.withDayOfMonth(1));
        List<PeriodComparison> periods=jdbc.query("""
            WITH pagos AS (SELECT id_obligacion,sum(valor_pagado) total FROM sagab.pago
              WHERE estado_revision='APROBADO' GROUP BY id_obligacion)
            SELECT r.anio_lectivo periodo,sum(o.valor) emitido,sum(coalesce(p.total,0)) recaudado,
              sum(greatest(o.valor-coalesce(p.total,0),0)) pendiente,count(*) obligaciones,
              count(*) FILTER(WHERE o.estado='VENCIDO') vencidas
            FROM sagab.obligacion_pago o JOIN sagab.rubro r USING(id_rubro) LEFT JOIN pagos p USING(id_obligacion)
            WHERE o.estado<>'ANULADO' GROUP BY r.anio_lectivo ORDER BY r.anio_lectivo DESC LIMIT 10
            """,(r,n)->new PeriodComparison(r.getString("periodo"),r.getBigDecimal("emitido"),r.getBigDecimal("recaudado"),r.getBigDecimal("pendiente"),r.getLong("obligaciones"),r.getLong("vencidas")));
        return new Analytics(months,periods);
    }

}
