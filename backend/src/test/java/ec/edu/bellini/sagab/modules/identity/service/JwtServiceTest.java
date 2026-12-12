package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {

    @Test
    void tokenMinimoIncluyeIdentidadInternaVersionYClaimsTemporales() {
        JwtService service = new JwtService(
                "secreto-de-pruebas-con-mas-de-treinta-y-dos-bytes", 15);
        Usuario usuario = new Usuario();
        usuario.setId(17L);
        usuario.setEmail("seguridad@bellini.edu.ec");
        usuario.setNombres("Cuenta");
        usuario.setApellidos("Seguridad");
        usuario.setAuthVersion(6);

        var claims = service.validar(service.generarAccessToken(usuario));

        assertEquals(6, ((Number) claims.get("av")).intValue());
        assertEquals("17", claims.getSubject());
        assertEquals("sagab-api", claims.getIssuer());
        assertTrueAudience(claims);
        assertNotNull(claims.getId());
        assertNotNull(claims.getIssuedAt());
        assertNotNull(claims.getNotBefore());
        assertNotNull(claims.getExpiration());
        assertFalse(claims.containsKey("uid"));
        assertFalse(claims.containsKey("email"));
        assertFalse(claims.containsKey("nombre"));
        assertFalse(claims.containsKey("roles"));
    }

    @Test
    void rechazaEmisorOAudienciaDistintosAunqueLaFirmaCoincida() {
        String secreto = "secreto-de-pruebas-con-mas-de-treinta-y-dos-bytes";
        JwtService emisor = new JwtService(secreto, 15, "sagab-api", "sagab-web");
        JwtService otroContrato = new JwtService(secreto, 15, "otra-api", "otra-web");
        Usuario usuario = new Usuario();
        usuario.setId(17L);

        assertThrows(JwtException.class,
                () -> otroContrato.validar(emisor.generarAccessToken(usuario)));
    }

    private void assertTrueAudience(io.jsonwebtoken.Claims claims) {
        org.junit.jupiter.api.Assertions.assertTrue(claims.getAudience().contains("sagab-web"));
    }
}
