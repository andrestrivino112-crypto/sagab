package ec.edu.bellini.sagab.database;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatriculaSinCuentaFamiliarMigrationContractTest {

    private static final String ARCHIVO = "35_matricula_representante_sin_cuenta.sql";
    private static String sql;

    @BeforeAll
    static void cargar() throws IOException {
        Path archivo = List.of(Path.of("database", ARCHIVO), Path.of("..", "database", ARCHIVO)).stream()
                .filter(Files::isRegularFile)
                .findFirst()
                .orElseThrow(() -> new IOException("No se encontró " + ARCHIVO));
        sql = Files.readString(archivo);
    }

    @Test
    void esAditivaTransaccionalIdempotenteYSerializada() {
        assertTrue(sql.contains("\\set ON_ERROR_STOP on"));
        assertTrue(sql.contains("BEGIN;"));
        assertTrue(sql.contains("COMMIT;"));
        assertTrue(sql.contains("pg_advisory_xact_lock"));
        assertTrue(sql.contains("ADD COLUMN IF NOT EXISTS representante_nombres"));
        assertTrue(sql.contains("ADD COLUMN IF NOT EXISTS representante_cedula"));
        assertTrue(sql.contains("to_regclass('sagab.estudiante')"));
    }

    @Test
    void noCreaNiEliminaCuentasYRedactaCedulas() {
        String normalizado = sql.toLowerCase();
        assertFalse(normalizado.matches("(?s).*insert\\s+into\\s+sagab\\.usuario\\b.*"));
        assertFalse(normalizado.matches("(?s).*insert\\s+into\\s+sagab\\.representante\\b.*"));
        assertFalse(normalizado.matches("(?s).*delete\\s+from\\s+sagab\\.(usuario|representante)\\b.*"));
        assertTrue(sql.contains("- 'hash_password' - 'cedula' - 'representante_cedula'"));
    }

    @Test
    void conservaDatosHistoricosSinReemplazarDatosNuevos() {
        assertTrue(sql.contains("COALESCE(e.representante_nombres, u.nombres)"));
        assertTrue(sql.contains("COALESCE(e.representante_email, u.email)"));
        assertTrue(sql.contains("WHERE e.id_representante = r.id_representante"));
    }
}
