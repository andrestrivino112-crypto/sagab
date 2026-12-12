package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

/** Emisión y validación de tokens JWT (HS256). */
@Service
public class JwtService {

    private final SecretKey clave;
    private final long minutosAcceso;
    private final String emisor;
    private final String audiencia;

    @Autowired
    public JwtService(
            @Value("${sagab.jwt.secret}") String secreto,
            @Value("${sagab.jwt.access-minutes}") long minutosAcceso,
            @Value("${sagab.jwt.issuer:sagab-api}") String emisor,
            @Value("${sagab.jwt.audience:sagab-web}") String audiencia) {
        if (secreto == null || secreto.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("sagab.jwt.secret debe tener al menos 32 bytes");
        }
        if (minutosAcceso < 1 || minutosAcceso > 60
                || emisor == null || emisor.isBlank()
                || audiencia == null || audiencia.isBlank()) {
            throw new IllegalStateException("La configuración JWT no es válida");
        }
        this.clave = Keys.hmacShaKeyFor(secreto.getBytes(StandardCharsets.UTF_8));
        this.minutosAcceso = minutosAcceso;
        this.emisor = emisor;
        this.audiencia = audiencia;
    }

    JwtService(String secreto, long minutosAcceso) {
        this(secreto, minutosAcceso, "sagab-api", "sagab-web");
    }

    public String generarAccessToken(Usuario u) {
        Instant ahora = Instant.now();
        return Jwts.builder()
                // No incluir correo, nombre ni roles: son datos personales/mutables y el filtro
                // carga siempre la autoridad vigente desde PostgreSQL.
                .subject(Long.toString(u.getId()))
                .claim("av", u.getAuthVersion())
                .issuer(emisor)
                .audience().add(audiencia).and()
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(ahora))
                .notBefore(Date.from(ahora))
                .expiration(Date.from(ahora.plus(minutosAcceso, ChronoUnit.MINUTES)))
                .signWith(clave, Jwts.SIG.HS256)
                .compact();
    }

    /** Devuelve los claims si el token es válido; lanza JwtException si no. */
    public Claims validar(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(clave)
                .sig().clear().add(Jwts.SIG.HS256).and()
                .requireIssuer(emisor)
                .requireAudience(audiencia)
                .clockSkewSeconds(30)
                .build()
                .parseSignedClaims(token).getPayload();
        if (claims.getSubject() == null || claims.getSubject().isBlank()
                || claims.getId() == null || claims.getId().isBlank()
                || claims.getIssuedAt() == null || claims.getNotBefore() == null
                || claims.getExpiration() == null) {
            throw new MalformedJwtException("JWT sin claims obligatorios");
        }
        return claims;
    }
}
