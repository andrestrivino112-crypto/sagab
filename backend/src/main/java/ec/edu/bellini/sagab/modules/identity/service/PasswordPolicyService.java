package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.nio.charset.StandardCharsets;

/** Política de frases de acceso: longitud, normalización y bloqueo de valores previsibles. */
@Service
public class PasswordPolicyService {

    private static final int MINIMO = 8;
    private static final int MAXIMO = 64;
    private static final Set<String> COMUNES = Set.of(
            "password", "password123", "contrasena", "contrasena123", "administrador",
            "administrador123", "qwertyuiop", "12345678", "123456789012345", "abcdefgh",
            "abc12345", "iloveyou", "sagab", "sagab123", "sagab2026",
            "unidadeducativa", "unidadeducativabellini", "bellini", "bellini2026");

    public String validarYNormalizar(String clave, Usuario usuario) {
        if (clave == null) throw new IllegalArgumentException("La contraseña es obligatoria");
        String normalizada = Normalizer.normalize(clave, Normalizer.Form.NFC);
        int longitud = normalizada.codePointCount(0, normalizada.length());
        if (longitud < MINIMO || longitud > MAXIMO) {
            throw new IllegalArgumentException(
                    "La contraseña debe tener entre 8 y 64 caracteres");
        }
        // BCrypt solo procesa con seguridad hasta 72 bytes; impedir truncamiento evita que dos
        // frases Unicode largas terminen compartiendo el mismo prefijo efectivo.
        if (normalizada.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException(
                    "La contraseña usa demasiados bytes; reduzca algunos caracteres Unicode");
        }

        String comparable = comparable(normalizada);
        if (COMUNES.contains(comparable) || esPrevisible(comparable)) {
            throw new IllegalArgumentException(
                    "La contraseña elegida es demasiado común; use una contraseña única y difícil de adivinar");
        }
        if (usuario != null) validarContexto(comparable, usuario);
        return normalizada;
    }

    private void validarContexto(String clave, Usuario usuario) {
        if (contieneDato(clave, usuario.getCedula(), 6)
                || contieneDato(clave, usuario.getUsername(), 4)
                || contieneDato(clave, localPart(usuario.getEmail()), 4)
                || contieneNombre(clave, usuario.getNombres())
                || contieneNombre(clave, usuario.getApellidos())) {
            throw new IllegalArgumentException(
                    "La contraseña no puede basarse en su usuario, correo, nombre o documento");
        }
    }

    private boolean contieneDato(String clave, String dato, int minimo) {
        if (dato == null) return false;
        String valor = comparable(dato);
        return valor.length() >= minimo && clave.contains(valor);
    }

    private boolean contieneNombre(String clave, String nombres) {
        if (nombres == null) return false;
        String sinAcentos = Normalizer.normalize(nombres, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
        for (String parte : sinAcentos.split("[^a-z0-9]+")) {
            if (parte.length() >= 4 && clave.contains(parte)) return true;
        }
        return false;
    }

    private boolean esPrevisible(String clave) {
        if (clave.matches("\\d+")
                || clave.contains("123456")
                || clave.contains("qwerty")
                || clave.contains("asdfgh")
                || clave.contains("password")
                || clave.contains("contrasena")) return true;
        for (int periodo = 1; periodo <= Math.min(4, clave.length() / 2); periodo++) {
            if (clave.length() % periodo == 0
                    && clave.substring(0, periodo).repeat(clave.length() / periodo).equals(clave)) {
                return true;
            }
        }
        return false;
    }

    private String localPart(String email) {
        if (email == null) return null;
        int arroba = email.indexOf('@');
        return arroba < 0 ? email : email.substring(0, arroba);
    }

    private String comparable(String valor) {
        String nfd = Normalizer.normalize(valor, Normalizer.Form.NFD);
        return nfd.replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }
}
