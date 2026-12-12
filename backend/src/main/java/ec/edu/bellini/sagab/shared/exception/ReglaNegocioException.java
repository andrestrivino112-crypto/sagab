package ec.edu.bellini.sagab.shared.exception;

/** Regla de negocio incumplida por un campo concreto (HTTP 400). */
public class ReglaNegocioException extends IllegalArgumentException {
    private final String campo;

    public ReglaNegocioException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String campo() {
        return campo;
    }
}
