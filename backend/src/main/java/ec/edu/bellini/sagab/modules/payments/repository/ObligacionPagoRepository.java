package ec.edu.bellini.sagab.modules.payments.repository;

import ec.edu.bellini.sagab.modules.payments.entity.ObligacionPago;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ObligacionPagoRepository extends JpaRepository<ObligacionPago, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ObligacionPago o where o.id = :id")
    Optional<ObligacionPago> bloquear(@Param("id") Long id);

    List<ObligacionPago> findByEstudianteIdOrderByFechaVencimientoDesc(Long idEstudiante);

    /** Evita duplicar la obligación del mes si el estudiante (o un admin) ya generó una para este rubro. */
    Optional<ObligacionPago> findByEstudianteIdAndRubroIdAndMes(Long idEstudiante, Integer idRubro, LocalDate mes);

    /**
     * Alta idempotente respaldada por la restricción UNIQUE de la base. El patrón anterior
     * "buscar y luego insertar" permitía que dos peticiones concurrentes intentaran crear la
     * misma obligación y una terminara en error. ON CONFLICT convierte esa carrera legítima en
     * una reutilización segura del registro que ganó.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO sagab.obligacion_pago
                (id_estudiante, id_rubro, mes, valor, fecha_vencimiento, estado)
            VALUES
                (:idEstudiante, :idRubro, :mes, :valor, :fechaVencimiento,
                 'PENDIENTE'::sagab.estado_pago)
            ON CONFLICT (id_estudiante, id_rubro, mes) DO NOTHING
            """, nativeQuery = true)
    int crearSiNoExiste(@Param("idEstudiante") Long idEstudiante,
                        @Param("idRubro") Integer idRubro,
                        @Param("mes") LocalDate mes,
                        @Param("valor") BigDecimal valor,
                        @Param("fechaVencimiento") LocalDate fechaVencimiento);

    /** Estudiantes distintos con al menos una obligación vencida — KPI "estudiantes en mora". */
    @Query("SELECT COUNT(DISTINCT o.estudiante.id) FROM ObligacionPago o WHERE o.estado = :estado")
    long contarEstudiantesPorEstado(@Param("estado") ObligacionPago.EstadoPago estado);

    /** Job diario: transiciona a VENCIDO lo que ya pasó de fecha y seguía PENDIENTE. */
    @Modifying
    @Query("UPDATE ObligacionPago o SET o.estado = :nuevo WHERE o.estado = :actual AND o.fechaVencimiento < :hoy")
    int actualizarEstadoPorVencimiento(@Param("actual") ObligacionPago.EstadoPago actual,
                                       @Param("nuevo") ObligacionPago.EstadoPago nuevo, @Param("hoy") LocalDate hoy);

    /**
     * Un registro por estudiante con al menos una obligación VENCIDO, con el total pendiente y los
     * datos de contacto del representante — respalda el drill-down "Estudiantes en mora" del
     * Dashboard. Agregado en una sola consulta (evita N+1 al recorrer estudiante por estudiante).
     */
    @Query(value = """
            SELECT e.id_estudiante                       AS idEstudiante,
                   e.codigo                               AS codigo,
                   e.apellidos || ' ' || e.nombres         AS nombreCompleto,
                   CASE WHEN p.id_paralelo IS NULL THEN NULL ELSE p.nivel || ' ' || p.seccion END AS paralelo,
                   COALESCE(NULLIF(BTRIM(CONCAT_WS(' ', e.representante_apellidos, e.representante_nombres)), ''),
                            CASE WHEN ur.id_usuario IS NULL THEN NULL ELSE ur.apellidos || ' ' || ur.nombres END) AS representante,
                   COALESCE(e.representante_telefono, ur.telefono) AS representanteTelefono,
                   COALESCE(e.representante_email, ur.email) AS representanteEmail,
                   SUM(greatest(o.valor - coalesce(pa.total_aprobado, 0), 0)) AS valorPendiente,
                   MIN(o.fecha_vencimiento)                AS fechaVencimientoMasAntigua,
                   COUNT(*)                                AS obligacionesVencidas
            FROM sagab.obligacion_pago o
            JOIN sagab.estudiante e ON e.id_estudiante = o.id_estudiante
            LEFT JOIN sagab.paralelo p ON p.id_paralelo = e.id_paralelo
            LEFT JOIN sagab.representante r ON r.id_representante = e.id_representante
            LEFT JOIN sagab.usuario ur ON ur.id_usuario = r.id_usuario
            LEFT JOIN (
                SELECT id_obligacion, SUM(valor_pagado) AS total_aprobado
                FROM sagab.pago WHERE estado_revision = 'APROBADO' GROUP BY id_obligacion
            ) pa ON pa.id_obligacion = o.id_obligacion
            WHERE o.estado = 'VENCIDO' AND e.activo
            GROUP BY e.id_estudiante, e.codigo, e.apellidos, e.nombres, p.id_paralelo, p.nivel, p.seccion,
                     e.representante_apellidos, e.representante_nombres,
                     e.representante_telefono, e.representante_email,
                     ur.id_usuario, ur.apellidos, ur.nombres, ur.telefono, ur.email
            ORDER BY fechaVencimientoMasAntigua ASC
            LIMIT 500
            """, nativeQuery = true)
    List<EstudianteMoraProjection> buscarEstudiantesEnMora();

    /** Lista administrativa completa de saldos pendientes. Incluye obligaciones PENDIENTE y
     * VENCIDO y descuenta abonos aprobados para no inflar el valor mostrado. */
    @Query(value = """
            SELECT e.id_estudiante AS idEstudiante, e.codigo AS codigo,
                   e.apellidos || ' ' || e.nombres AS nombreCompleto,
                   p.nivel AS curso, p.seccion AS paralelo,
                   COALESCE(NULLIF(BTRIM(CONCAT_WS(' ', e.representante_apellidos, e.representante_nombres)), ''),
                            CASE WHEN ur.id_usuario IS NULL THEN NULL ELSE ur.apellidos || ' ' || ur.nombres END) AS representante,
                   COALESCE(e.representante_email, ur.email) AS representanteEmail,
                   COALESCE(e.representante_telefono, ur.telefono) AS representanteTelefono,
                   SUM(greatest(o.valor - coalesce(pa.total_aprobado, 0), 0)) AS valorTotalPendiente,
                   COUNT(*) AS cantidadObligaciones,
                   COUNT(*) FILTER (WHERE o.estado = 'VENCIDO') AS obligacionesVencidas,
                   MIN(o.fecha_vencimiento) AS fechaVencimientoMasAntigua
            FROM sagab.obligacion_pago o
            JOIN sagab.estudiante e ON e.id_estudiante = o.id_estudiante
            LEFT JOIN sagab.paralelo p ON p.id_paralelo = e.id_paralelo
            LEFT JOIN sagab.representante r ON r.id_representante = e.id_representante
            LEFT JOIN sagab.usuario ur ON ur.id_usuario = r.id_usuario
            LEFT JOIN (
                SELECT id_obligacion, SUM(valor_pagado) AS total_aprobado
                FROM sagab.pago WHERE estado_revision = 'APROBADO'
                GROUP BY id_obligacion
            ) pa ON pa.id_obligacion = o.id_obligacion
            WHERE e.activo = true AND o.estado IN ('PENDIENTE', 'VENCIDO')
            GROUP BY e.id_estudiante, e.codigo, e.apellidos, e.nombres, p.nivel, p.seccion,
                     e.representante_apellidos, e.representante_nombres,
                     e.representante_email, e.representante_telefono,
                     ur.id_usuario, ur.apellidos, ur.nombres, ur.email, ur.telefono
            HAVING SUM(greatest(o.valor - coalesce(pa.total_aprobado, 0), 0)) > 0
            ORDER BY MIN(o.fecha_vencimiento), e.apellidos, e.nombres
            """, nativeQuery = true)
    List<ValorPendienteProjection> buscarValoresPendientes();

    @Query(value = """
            SELECT count(*) FROM (
                SELECT e.id_estudiante
                FROM sagab.obligacion_pago o
                JOIN sagab.estudiante e ON e.id_estudiante = o.id_estudiante
                LEFT JOIN (
                    SELECT id_obligacion, SUM(valor_pagado) AS total_aprobado
                    FROM sagab.pago WHERE estado_revision = 'APROBADO'
                    GROUP BY id_obligacion
                ) pa ON pa.id_obligacion = o.id_obligacion
                WHERE e.activo = true AND o.estado IN ('PENDIENTE', 'VENCIDO')
                GROUP BY e.id_estudiante
                HAVING SUM(greatest(o.valor - coalesce(pa.total_aprobado, 0), 0)) > 0
            ) pendientes
            """, nativeQuery = true)
    long contarEstudiantesConValoresPendientes();

    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM sagab.obligacion_pago o
                JOIN sagab.estudiante e ON e.id_estudiante = o.id_estudiante
                LEFT JOIN (
                    SELECT id_obligacion, SUM(valor_pagado) AS total_aprobado
                    FROM sagab.pago WHERE estado_revision = 'APROBADO'
                    GROUP BY id_obligacion
                ) pa ON pa.id_obligacion = o.id_obligacion
                WHERE e.id_estudiante = :idEstudiante AND e.activo = true
                  AND o.estado IN ('PENDIENTE', 'VENCIDO')
                  AND greatest(o.valor - coalesce(pa.total_aprobado, 0), 0) > 0
            )
            """, nativeQuery = true)
    boolean tieneValoresPendientes(@Param("idEstudiante") Long idEstudiante);

    interface EstudianteMoraProjection {
        Long getIdEstudiante();
        String getCodigo();
        String getNombreCompleto();
        String getParalelo();
        String getRepresentante();
        String getRepresentanteTelefono();
        String getRepresentanteEmail();
        BigDecimal getValorPendiente();
        LocalDate getFechaVencimientoMasAntigua();
        Long getObligacionesVencidas();
    }

    interface ValorPendienteProjection {
        Long getIdEstudiante();
        String getCodigo();
        String getNombreCompleto();
        String getCurso();
        String getParalelo();
        String getRepresentante();
        String getRepresentanteEmail();
        String getRepresentanteTelefono();
        BigDecimal getValorTotalPendiente();
        Long getCantidadObligaciones();
        Long getObligacionesVencidas();
        LocalDate getFechaVencimientoMasAntigua();
    }
}
