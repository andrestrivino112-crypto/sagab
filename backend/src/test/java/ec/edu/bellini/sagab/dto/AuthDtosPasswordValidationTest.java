package ec.edu.bellini.sagab.dto;

import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AuthDtosPasswordValidationTest {

    @Test
    void todaContraseñaNuevaUsaElContratoDeOchoASesentaYCuatroCaracteres() {
        assertAll(
                () -> verificarLimites(AuthDtos.CambiarClaveRequest.class, "claveNueva"),
                () -> verificarLimites(AuthDtos.CompletarCredencialRequest.class, "claveNueva"));
    }

    private void verificarLimites(Class<? extends Record> tipo, String nombreComponente)
            throws NoSuchMethodException {
        Size size = tipo.getDeclaredMethod(nombreComponente).getAnnotation(Size.class);
        assertNotNull(size);
        assertEquals(8, size.min());
        assertEquals(64, size.max());
    }
}
