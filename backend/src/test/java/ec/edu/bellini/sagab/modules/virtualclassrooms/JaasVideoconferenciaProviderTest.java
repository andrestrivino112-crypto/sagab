package ec.edu.bellini.sagab.modules.virtualclassrooms;

import ec.edu.bellini.sagab.modules.teachers.entity.Docente;

import ec.edu.bellini.sagab.modules.virtualclassrooms.service.JaasVideoconferenciaProvider;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class JaasVideoconferenciaProviderTest {
    @TempDir Path temporal;
    @Test void deshabilitadoEsEstadoExplicitoSinCredencialesPublicas() {
        var proveedor = new JaasVideoconferenciaProvider("DESHABILITADO","","","");
        assertFalse(proveedor.estado().configurado());
        assertThrows(IllegalArgumentException.class,()->proveedor.emitirAcceso("sagab-room",1L,"Participante",false,
                Instant.now(),Instant.now().plusSeconds(60)));
    }
    @Test void configuracionParcialNoPermiteArranqueInseguro() {
        assertThrows(IllegalStateException.class,()->new JaasVideoconferenciaProvider("JAAS","","",""));
        assertThrows(IllegalStateException.class,()->new JaasVideoconferenciaProvider("PUBLIC","","",""));
    }
    @Test void jwtFirmaSalaLiteralYSeparaParticipanteDeModerador() throws Exception {
        var generador=KeyPairGenerator.getInstance("RSA"); generador.initialize(4096); var claves=generador.generateKeyPair();
        Path privada=temporal.resolve("private.pem");
        Files.writeString(privada,"-----BEGIN PRIVATE KEY-----\n"+Base64.getEncoder()
                .encodeToString(claves.getPrivate().getEncoded())+"\n-----END PRIVATE KEY-----");
        var proveedor = new JaasVideoconferenciaProvider("JAAS","vpaas-magic-cookie-abc",
                "vpaas-magic-cookie-abc/key",privada.toString());
        Instant ahora=Instant.now();
        var acceso=proveedor.emitirAcceso("sagab-room",5L,"Participante",false,ahora,ahora.plusSeconds(60));
        var claims=Jwts.parser().verifyWith(claves.getPublic()).build().parseSignedClaims(acceso.jwt()).getPayload();
        assertEquals("sagab-room",claims.get("room")); assertEquals("chat",claims.getIssuer());
        assertTrue(claims.getAudience().contains("jitsi")); assertEquals("vpaas-magic-cookie-abc",claims.getSubject());
        Map<?,?> contexto=(Map<?,?>)claims.get("context"); Map<?,?> usuario=(Map<?,?>)contexto.get("user");
        assertEquals("false",usuario.get("moderator")); assertFalse(usuario.containsKey("email"));
        var moderador=proveedor.emitirAcceso("sagab-room",5L,"Docente",true,ahora,ahora.plusSeconds(60));
        Map<?,?> datos=(Map<?,?>)Jwts.parser().verifyWith(claves.getPublic()).build()
                .parseSignedClaims(moderador.jwt()).getPayload().get("context");
        assertEquals("true",((Map<?,?>)datos.get("user")).get("moderator"));
        assertThrows(IllegalArgumentException.class,()->proveedor.emitirAcceso("*",5L,"Participante",false,ahora,
                ahora.plusSeconds(60)));
    }
}
