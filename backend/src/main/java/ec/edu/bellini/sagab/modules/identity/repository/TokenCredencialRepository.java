package ec.edu.bellini.sagab.modules.identity.repository;

import ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface TokenCredencialRepository extends JpaRepository<TokenCredencial, Long> {

    @Query("SELECT t.usuario.id FROM TokenCredencial t WHERE t.tokenHash = :hash")
    Optional<Long> findUsuarioIdByTokenHash(@Param("hash") String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT t FROM TokenCredencial t WHERE t.tokenHash = :hash
            """)
    Optional<TokenCredencial> findByTokenHashForUpdate(@Param("hash") String hash);

    @Modifying
    @Query("""
            UPDATE TokenCredencial t
            SET t.revocadoEn = :ahora
            WHERE t.usuario.id = :idUsuario AND t.tipo = :tipo
              AND t.usadoEn IS NULL AND t.revocadoEn IS NULL
            """)
    int revocarVigentes(@Param("idUsuario") Long idUsuario,
                        @Param("tipo") TokenCredencial.Tipo tipo,
                        @Param("ahora") OffsetDateTime ahora);

    boolean existsByUsuarioIdAndTipoAndUsadoEnIsNullAndRevocadoEnIsNull(
            Long idUsuario, TokenCredencial.Tipo tipo);

    @Modifying
    @Query("""
            UPDATE TokenCredencial t
            SET t.envioEstado = 'ENVIADO', t.intentosEnvio = t.intentosEnvio + 1,
                t.ultimoErrorEn = NULL
            WHERE t.id = :id
            """)
    int marcarEnviado(@Param("id") Long id);

    @Modifying
    @Query("""
            UPDATE TokenCredencial t
            SET t.envioEstado = 'FALLIDO', t.intentosEnvio = t.intentosEnvio + 1,
                t.ultimoErrorEn = :ahora
            WHERE t.id = :id
            """)
    int marcarFallido(@Param("id") Long id, @Param("ahora") OffsetDateTime ahora);
}
