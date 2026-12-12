package ec.edu.bellini.sagab.modules.payments.repository;

import ec.edu.bellini.sagab.modules.payments.entity.Pago;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface PagoRepository extends JpaRepository<Pago, Long> {
    boolean existsByObligacionId(Long idObligacion);

    @Query("select p.obligacion.id from Pago p where p.id = :id")
    Optional<Long> idObligacion(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pago p where p.id = :id")
    Optional<Pago> bloquear(@Param("id") Long id);

    Optional<Pago> findByObligacionIdAndRegistradoPorAndClaveIdempotencia(
            Long idObligacion, Long registradoPor, String claveIdempotencia);
    List<Pago> findByObligacionIdOrderByFechaPagoDesc(Long idObligacion);

    /** Trae de una sola consulta los pagos de un lote de obligaciones (evita N+1 al listar el estado de cuenta). */
    List<Pago> findByObligacionIdInOrderByFechaPagoDesc(List<Long> idsObligacion);

    /** Cola de revisión del admin: transferencias pendientes de aprobar/rechazar. Acotada con Pageable
     * (temporada de matrícula/cobro puede acumular muchos comprobantes de golpe). */
    List<Pago> findByEstadoRevisionOrderByFechaPagoAsc(Pago.EstadoRevision estadoRevision, Pageable pageable);

    long countByEstadoRevision(Pago.EstadoRevision estadoRevision);

    /** Detección de comprobante duplicado: la misma imagen/PDF ya se subió para esta obligación. */
    boolean existsByObligacionIdAndComprobanteHash(Long idObligacion, String comprobanteHash);
}
