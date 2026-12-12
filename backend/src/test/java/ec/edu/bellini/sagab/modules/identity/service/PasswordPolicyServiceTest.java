package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import org.junit.jupiter.api.Test;

import java.text.Normalizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PasswordPolicyServiceTest {

    private final PasswordPolicyService service = new PasswordPolicyService();

    @Test
    void aceptaFraseLargaYLaNormalizaANfc() {
        Usuario usuario = usuario();
        String descompuesta = "Una frase muy larga cafe\u0301 #47";

        String normalizada = service.validarYNormalizar(descompuesta, usuario);

        assertEquals(Normalizer.normalize(descompuesta, Normalizer.Form.NFC), normalizada);
    }

    @Test
    void aceptaOchoCaracteresYRechazaLongitudFueraDeOchoYSesentaYCuatro() {
        assertEquals("Sol#9Mar", service.validarYNormalizar("Sol#9Mar", usuario()));
        assertThrows(IllegalArgumentException.class,
                () -> service.validarYNormalizar("Sol#9Ma", usuario()));
        assertThrows(IllegalArgumentException.class,
                () -> service.validarYNormalizar("x".repeat(65), usuario()));
        assertThrows(IllegalArgumentException.class,
                () -> service.validarYNormalizar("🔐".repeat(30), usuario()));
    }

    @Test
    void rechazaComunesYDatosContextualesAunqueCambienAcentosOSeparadores() {
        assertThrows(IllegalArgumentException.class,
                () -> service.validarYNormalizar("abcdefgh", usuario()));
        assertThrows(IllegalArgumentException.class,
                () -> service.validarYNormalizar("123456789012345", usuario()));
        assertThrows(IllegalArgumentException.class,
                () -> service.validarYNormalizar("abcd".repeat(4), usuario()));
        assertThrows(IllegalArgumentException.class,
                () -> service.validarYNormalizar("Frase-1710034065-segura", usuario()));
        assertThrows(IllegalArgumentException.class,
                () -> service.validarYNormalizar("cuenta.prueba-frase-segura", usuario()));
        assertThrows(IllegalArgumentException.class,
                () -> service.validarYNormalizar("Frase-Maria-distinta-2026", usuario()));
    }

    private Usuario usuario() {
        Usuario usuario = new Usuario();
        usuario.setUsername("cuenta.prueba");
        usuario.setEmail("cuenta.prueba@bellini.edu.ec");
        usuario.setCedula("1710034065");
        usuario.setNombres("María Elena");
        usuario.setApellidos("Pérez López");
        return usuario;
    }
}
