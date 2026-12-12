package ec.edu.bellini.sagab.shared.exception;

/** El valor choca con un registro existente (HTTP 409). */
public class DuplicadoException extends ReglaNegocioException {
    public DuplicadoException(String campo, String mensaje) {
        super(campo, mensaje);
    }
}
