package ec.edu.bellini.sagab.modules.storage.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class FileValidationServiceTest {

    private final FileValidationService service = new FileValidationService();

    @Test
    void aceptaTxtUtf8RealYCalculaHash() {
        var archivo = new MockMultipartFile("archivo", "guia.txt", "text/plain",
                "Guía académica DECE\nLínea 2".getBytes(StandardCharsets.UTF_8));

        var resultado = service.validarMaterialClase(archivo, 1024);

        assertEquals(FileValidationService.TipoArchivo.TEXTO, resultado.tipo());
        assertEquals("text/plain; charset=utf-8", resultado.mimeType());
        assertEquals(64, resultado.hashSha256().length());
    }

    @Test
    void rechazaBinarioDisfrazadoDeTxt() {
        var archivo = new MockMultipartFile("archivo", "malicioso.txt", "text/plain",
                new byte[] { 't', 'e', 'x', 't', 0, 1, 2 });

        assertThrows(IllegalArgumentException.class,
                () -> service.validarMaterialClase(archivo, 1024));
    }

    @Test
    void rechazaExtensionPermitidaCuandoFirmaNoCoincide() {
        var archivo = new MockMultipartFile("archivo", "falso.pdf", "application/pdf",
                "esto no es un PDF".getBytes(StandardCharsets.UTF_8));

        assertThrows(IllegalArgumentException.class,
                () -> service.validarMaterialClase(archivo, 1024));
    }

    @Test
    void entregaAceptaPresentacionAudioTextoYComprimido() {
        var presentacion = new MockMultipartFile("archivo", "exposicion.ppt", "application/vnd.ms-powerpoint",
                new byte[] {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1});
        var audio = new MockMultipartFile("archivo", "explicacion.mp3", "audio/mpeg",
                new byte[] {'I', 'D', '3', 4, 0, 0});
        var texto = new MockMultipartFile("archivo", "respuesta.md", "text/markdown",
                "# Mi tarea".getBytes(StandardCharsets.UTF_8));
        var comprimido = new MockMultipartFile("archivo", "proyecto.7z", "application/x-7z-compressed",
                new byte[] {0x37, 0x7A, (byte) 0xBC, (byte) 0xAF, 0x27, 0x1C, 0, 4});

        assertEquals(FileValidationService.TipoArchivo.DOC_ANTIGUO, service.validarDeber(presentacion, 1024).tipo());
        assertEquals(FileValidationService.TipoArchivo.AUDIO, service.validarDeber(audio, 1024).tipo());
        assertEquals(FileValidationService.TipoArchivo.TEXTO, service.validarDeber(texto, 1024).tipo());
        assertEquals(FileValidationService.TipoArchivo.SEVEN_ZIP, service.validarDeber(comprimido, 1024).tipo());
    }

    @Test
    void entregaAceptaFotoHeicDeCelular() {
        var heic = new MockMultipartFile("archivo", "foto.heic", "image/heic",
                new byte[] {0, 0, 0, 24, 'f', 't', 'y', 'p', 'h', 'e', 'i', 'c', 0, 0, 0, 0});

        var resultado = service.validarDeber(heic, 1024);

        assertEquals(FileValidationService.TipoArchivo.IMAGEN, resultado.tipo());
        assertEquals("image/heic", resultado.mimeType());
    }
}
