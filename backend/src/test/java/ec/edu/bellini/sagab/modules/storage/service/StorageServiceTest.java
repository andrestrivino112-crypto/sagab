package ec.edu.bellini.sagab.modules.storage.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Value;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StorageServiceTest {

    @TempDir
    Path temporal;

    @Test
    void persisteYDescargaLocalConTokenFirmado() throws Exception {
        StorageService storage = local();
        String key = storage.generarClave("recursos/42", "guia.txt");
        byte[] contenido = "contenido persistente".getBytes(StandardCharsets.UTF_8);

        storage.subir(key, contenido, "text/plain");
        String url = storage.urlDescargaTemporal(key);
        String token = url.substring(url.lastIndexOf('/') + 1);
        StorageService.ArchivoLocal archivo = storage.resolverDescargaLocal(token);

        assertArrayEquals(contenido, Files.readAllBytes(archivo.ruta()));
        assertTrue(archivo.ruta().startsWith(temporal.toAbsolutePath()));

        storage.eliminar(key);
        assertFalse(Files.exists(archivo.ruta()));
    }

    @Test
    void generaRutaRelativaCuandoNoHayUrlPublicaConfigurada() {
        StorageService storage = local("");
        String key = storage.generarClave("recursos/42", "guia.txt");
        storage.subir(key, "contenido".getBytes(StandardCharsets.UTF_8), "text/plain");

        String url = storage.urlDescargaTemporal(key);

        assertTrue(url.startsWith("/api/storage/local/"));
        assertFalse(url.contains("localhost"));
    }

    @Test
    void conservaUrlAbsolutaCuandoSeConfiguraExplicitamente() {
        StorageService storage = local("https://api.ejemplo.test///");
        String key = storage.generarClave("recursos/42", "guia.txt");
        storage.subir(key, "contenido".getBytes(StandardCharsets.UTF_8), "text/plain");

        assertTrue(storage.urlDescargaTemporal(key)
                .startsWith("https://api.ejemplo.test/api/storage/local/"));
    }

    @Test
    void rechazaTokenManipulado() {
        StorageService storage = local();
        assertThrows(IllegalArgumentException.class,
                () -> storage.resolverDescargaLocal("cGF5bG9hZA.firma-falsa"));
    }

    @Test
    void noAceptaConfiguracionS3Parcial() {
        StorageService storage = new StorageService(null, "bucket", "", "auto", "", "",
                temporal.toString(), "http://localhost:8080", "secreto-de-prueba-con-mas-de-32-bytes");
        assertThrows(IllegalArgumentException.class,
                () -> storage.subir("recursos/x.txt", new byte[] { 1 }, "text/plain"));
    }

    @Test
    void firmaDescargasConSecretoSeparadoDelJwt() {
        var constructor = java.util.Arrays.stream(StorageService.class.getConstructors())
                .filter(c -> c.getParameterCount() == 9)
                .findFirst().orElseThrow();
        Value value = constructor.getParameters()[8].getAnnotation(Value.class);

        assertNotNull(value);
        assertEquals("${sagab.storage.download-signing-secret}", value.value());
    }

    private StorageService local() {
        return local("http://localhost:8080");
    }

    private StorageService local(String publicBaseUrl) {
        return new StorageService(null, "", "", "auto", "", "", temporal.toString(),
                publicBaseUrl, "secreto-de-prueba-con-mas-de-32-bytes");
    }
}
