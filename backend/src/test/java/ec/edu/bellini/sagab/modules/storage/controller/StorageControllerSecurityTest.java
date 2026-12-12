package ec.edu.bellini.sagab.modules.storage.controller;

import ec.edu.bellini.sagab.modules.storage.service.StorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StorageControllerSecurityTest {

    @TempDir Path tempDir;

    @Test
    void htmlSubidoSiempreSeDescargaComoBinarioAislado() throws Exception {
        Path archivo = tempDir.resolve("material.html");
        Files.writeString(archivo, "<script>parent.postMessage(sessionStorage.sagab_token, '*')</script>");
        StorageService storage = mock(StorageService.class);
        when(storage.resolverDescargaLocal("token-valido"))
                .thenReturn(new StorageService.ArchivoLocal(archivo, "text/html"));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new StorageController(storage)).build();

        mvc.perform(get("/api/storage/local/token-valido"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/octet-stream"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, startsWith("attachment;")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", "sandbox; default-src 'none'"));
    }
}
