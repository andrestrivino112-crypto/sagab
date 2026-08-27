package ec.edu.bellini.sagab.config;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.nio.charset.StandardCharsets;

/**
 * Valida que producción no arranque con secretos ausentes, previsibles o reutilizados.
 * Los valores jamás se incluyen en excepciones ni logs.
 */
@Component
public class SecretsGuard {

    public SecretsGuard(Environment environment) {
        String db = requerido(environment, "SAGAB_DB_PASSWORD");
        String jwt = requerido(environment, "SAGAB_JWT_SECRET");
        if (!esProduccion(environment)) return;

        String descarga = requerido(environment, "SAGAB_DOWNLOAD_SIGNING_SECRET");
        validarFortaleza("SAGAB_DB_PASSWORD", db, 24);
        validarFortaleza("SAGAB_JWT_SECRET", jwt, 32);
        validarFortaleza("SAGAB_DOWNLOAD_SIGNING_SECRET", descarga, 32);
        if (db.equals(jwt) || db.equals(descarga) || jwt.equals(descarga)) {
            throw new IllegalStateException(
                    "Los secretos de base, JWT y descarga deben ser distintos en producción");
        }
    }

    private static String requerido(Environment environment, String nombre) {
        String valor = environment.getProperty(nombre);
        if (valor == null || valor.isBlank()) {
            throw new IllegalStateException(nombre + " debe estar definida antes de arrancar");
        }
        return valor;
    }

    private static boolean esProduccion(Environment environment) {
        boolean perfil = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> "prod".equalsIgnoreCase(p) || "production".equalsIgnoreCase(p));
        String entorno = environment.getProperty("SAGAB_ENV", "");
        return perfil || "prod".equalsIgnoreCase(entorno)
                || "production".equalsIgnoreCase(entorno)
                || Boolean.parseBoolean(environment.getProperty("SAGAB_PRODUCTION", "false"));
    }

    private static void validarFortaleza(String nombre, String valor, int minimo) {
        String minusculas = valor.toLowerCase(Locale.ROOT);
        List<String> marcadores = List.of(
                "cambiar", "cambie", "changeme", "change-me", "replace-me", "placeholder",
                "ejemplo", "example", "default", "insecure", "dev-only", "password",
                "secret", "clave");
        if (valor.getBytes(StandardCharsets.UTF_8).length < minimo
                || marcadores.stream().anyMatch(minusculas::contains)
                || esRepetitivo(valor)) {
            throw new IllegalStateException(
                    nombre + " no cumple la política de secretos de producción");
        }
    }

    private static boolean esRepetitivo(String valor) {
        if (valor.chars().distinct().count() < 8) return true;
        for (int periodo = 1; periodo <= valor.length() / 2; periodo++) {
            if (valor.length() % periodo != 0) continue;
            String unidad = valor.substring(0, periodo);
            if (unidad.repeat(valor.length() / periodo).equals(valor)) return true;
        }
        return false;
    }
}
