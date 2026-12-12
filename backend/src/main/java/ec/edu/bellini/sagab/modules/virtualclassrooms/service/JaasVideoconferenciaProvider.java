package ec.edu.bellini.sagab.modules.virtualclassrooms.service;

import ec.edu.bellini.sagab.modules.virtualclassrooms.dto.response.AulaVirtualResponses;

import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.interfaces.RSAKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

/** JaaS documenta los permisos de moderador en JWT RS256; nunca usa salas públicas meet.jit.si. */
@Component
public class JaasVideoconferenciaProvider implements VideoconferenciaProvider {
    private final String proveedor;
    private final String appId;
    private final String keyId;
    private final PrivateKey clave;

    public JaasVideoconferenciaProvider(@Value("${SAGAB_VIDEO_PROVIDER:DESHABILITADO}") String proveedor,
            @Value("${SAGAB_JAAS_APP_ID:}") String appId,
            @Value("${SAGAB_JAAS_KEY_ID:}") String keyId,
            @Value("${SAGAB_JAAS_PRIVATE_KEY_FILE:}") String archivoClave) {
        this.proveedor = proveedor.trim().toUpperCase(java.util.Locale.ROOT);
        this.appId = appId.trim();
        this.keyId = keyId.trim();
        if (!this.proveedor.equals("JAAS") && !this.proveedor.equals("DESHABILITADO")) {
            throw new IllegalStateException("SAGAB_VIDEO_PROVIDER debe ser JAAS o DESHABILITADO");
        }
        if (this.proveedor.equals("DESHABILITADO")) { this.clave = null; return; }
        if (!this.appId.matches("vpaas-magic-cookie-[A-Za-z0-9]+")
                || !this.keyId.startsWith(this.appId + "/") || archivoClave.isBlank()) {
            throw new IllegalStateException("Configure AppID, key ID y archivo privado JaaS antes de habilitar videoconferencias");
        }
        try {
            String pem = Files.readString(Path.of(archivoClave));
            String contenido = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
            this.clave = KeyFactory.getInstance("RSA").generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(contenido)));
            if (((RSAKey) this.clave).getModulus().bitLength() < 4096) {
                throw new IllegalArgumentException("Clave RSA insuficiente");
            }
        } catch (Exception error) {
            throw new IllegalStateException("No se pudo cargar la clave privada JaaS PKCS8 RSA de 4096 bits");
        }
    }

    @Override public AulaVirtualResponses.ProveedorResponse estado() {
        return new AulaVirtualResponses.ProveedorResponse(proveedor, clave != null,
                clave == null ? "La videoconferencia no está configurada. Contacte a la administración."
                        : "JaaS configurado; la conexión externa requiere una cuenta y contrato vigentes.");
    }

    @Override public AulaVirtualResponses.AccesoResponse emitirAcceso(String sala, Long idUsuario, String nombre,
            boolean moderador, Instant ahora, Instant expira) {
        if (clave == null) throw new IllegalArgumentException(estado().mensaje());
        if (!sala.matches("[a-z0-9-]{1,80}") || !expira.isAfter(ahora)) {
            throw new IllegalArgumentException("La sesión no admite un acceso válido");
        }
        String jwt = Jwts.builder().header().keyId(keyId).and()
                .audience().add("jitsi").and().issuer("chat").subject(appId)
                .issuedAt(Date.from(ahora)).notBefore(Date.from(ahora.minusSeconds(5)))
                .expiration(Date.from(expira)).claim("room", sala)
                .claim("context", Map.of("user", Map.of("id", "sagab-" + idUsuario,
                        "name", nombre, "moderator", Boolean.toString(moderador)),
                        "room", Map.of("regex", false), "features", Map.of("recording", false,
                                "livestreaming", false, "transcription", false, "file-upload", false)))
                .signWith(clave, Jwts.SIG.RS256).compact();
        return new AulaVirtualResponses.AccesoResponse("JAAS", "8x8.vc", appId + "/" + sala, jwt,
                expira.atOffset(ZoneOffset.UTC), moderador,
                "https://8x8.vc/" + appId + "/" + sala + "?jwt=" + jwt);
    }
}
