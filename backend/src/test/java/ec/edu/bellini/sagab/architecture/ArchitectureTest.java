package ec.edu.bellini.sagab.architecture;

import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;

class ArchitectureTest {
    private static final Path ROOT = Path.of("src/main/java/ec/edu/bellini/sagab");
    private static final Pattern ACCESO_DIRECTO =
            Pattern.compile("\\b(?:JdbcClient|JdbcTemplate|NamedParameterJdbcTemplate|EntityManager|SqlSession)\\b");
    @Test void controladoresDeleganPersistenciaYLosServiciosNoEjecutanSql() throws Exception {
        try (var paths = Files.walk(ROOT)) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                String source = Files.readString(path);
                if (path.toString().contains("/controller/")) {
                    assertFalse(source.contains(".repository."), () -> path + " accede a repositorios");
                    assertFalse(ACCESO_DIRECTO.matcher(source).find(), () -> path + " contiene persistencia");
                }
                if (path.toString().contains("/service/")) {
                    assertFalse(ACCESO_DIRECTO.matcher(source).find(), () -> path + " debe delegar SQL al repositorio");
                }
                if (path.toString().contains("/repository/")) {
                    assertFalse(source.contains(".controller.") || source.contains("org.springframework.web."), () -> path + " depende de presentación");
                }
            }
        }
    }
    @Test void losContratosDeCadaModuloSeparanEntradaYSalida() throws Exception {
        try (var modulos = Files.list(ROOT.resolve("modules"))) {
            for (var modulo : modulos.toList()) {
                var dto = modulo.resolve("dto");
                if (!Files.isDirectory(dto)) continue;
                for (String direccion : List.of("request", "response")) {
                    var paquete = dto.resolve(direccion);
                    assertTrue(Files.isDirectory(paquete), () -> "Falta " + paquete);
                    try (var archivos = Files.list(paquete)) {
                        var contratos = archivos.filter(p -> p.toString().endsWith(".java")).toList();
                        assertFalse(contratos.isEmpty(), () -> paquete + " carece de contratos");
                        for (var archivo : contratos) {
                            String opuesta = direccion.equals("request") ? ".dto.response." : ".dto.request.";
                            assertFalse(Files.readString(archivo).contains(opuesta),
                                    () -> archivo + " mezcla contratos de entrada y salida");
                        }
                    }
                }
            }
        }
    }

    @Test void losModulosNuevosUsanContratosPublicosParaPersistenciaAjena() throws Exception {
        Pattern imports = Pattern.compile("import ec\\.edu\\.bellini\\.sagab\\.modules\\.([a-z]+)\\.repository\\.");
        for (String module : List.of("evaluations", "virtualclassrooms")) {
            try (var paths = Files.walk(ROOT.resolve("modules/" + module + "/service"))) {
                for (Path path : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                    var matcher = imports.matcher(Files.readString(path));
                    while (matcher.find()) assertEquals(module, matcher.group(1), path + " cruza un repositorio interno de otro módulo");
                }
            }
        }
    }
    @Test void noSeReintroducenPaquetesGlobalesDeDominio() throws Exception {
        for (String global : List.of("controller", "service", "repository", "model", "dto")) {
            Path path = ROOT.resolve(global);
            if (!Files.exists(path)) continue;
            try (var files = Files.list(path)) { assertEquals(0, files.filter(p -> p.toString().endsWith(".java")).count(), "Use modules/<funcionalidad>/<capa>"); }
        }
    }
}
