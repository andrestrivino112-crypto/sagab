package ec.edu.bellini.sagab.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SecretsGuardTest {

    private static final String DB = "Db-9xQ2!mL7@pR4#vT8$kN6&z";
    private static final String JWT = "Jwt_A7qL9-vR2xM8.pT4nK6!sW3cH5yZ1eB";
    private static final String DOWNLOAD = "Dwn_F5mQ8-zC2rJ7.pL4vN9!tA6xK3sY1uH";

    @Test
    void desarrolloMantieneObligatoriosDbYJwtPeroNoExigeSecretoDeDescargaSeparado() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("SAGAB_DB_PASSWORD", DB)
                .withProperty("SAGAB_JWT_SECRET", JWT);
        assertDoesNotThrow(() -> new SecretsGuard(env));
    }

    @Test
    void produccionExigeLosTresSecretosFuertesYDistintos() {
        MockEnvironment valido = produccion();
        assertDoesNotThrow(() -> new SecretsGuard(valido));

        MockEnvironment sinDescarga = new MockEnvironment()
                .withProperty("SAGAB_DB_PASSWORD", DB)
                .withProperty("SAGAB_JWT_SECRET", JWT);
        sinDescarga.setActiveProfiles("production");
        assertThrows(IllegalStateException.class, () -> new SecretsGuard(sinDescarga));
    }

    @Test
    void produccionRechazaPlaceholdersRepeticionesYReutilizacion() {
        MockEnvironment placeholder = produccion()
                .withProperty("SAGAB_DB_PASSWORD", "CAMBIAR_ESTA_CLAVE_DB_9xQ2mL7pR4vT8");
        assertThrows(IllegalStateException.class, () -> new SecretsGuard(placeholder));

        MockEnvironment repetido = produccion()
                .withProperty("SAGAB_JWT_SECRET", "abcd1234".repeat(4));
        assertThrows(IllegalStateException.class, () -> new SecretsGuard(repetido));

        MockEnvironment igual = produccion()
                .withProperty("SAGAB_DOWNLOAD_SIGNING_SECRET", JWT);
        assertThrows(IllegalStateException.class, () -> new SecretsGuard(igual));
    }

    private MockEnvironment produccion() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("SAGAB_DB_PASSWORD", DB)
                .withProperty("SAGAB_JWT_SECRET", JWT)
                .withProperty("SAGAB_DOWNLOAD_SIGNING_SECRET", DOWNLOAD);
        env.setActiveProfiles("production");
        return env;
    }
}
