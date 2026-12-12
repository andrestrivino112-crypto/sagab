package ec.edu.bellini.sagab.shared.exception;


import ec.edu.bellini.sagab.modules.audit.service.EventoSeguridadService;
import ec.edu.bellini.sagab.shared.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import jakarta.validation.ConstraintViolationException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Respuestas de error uniformes y sin fuga de información interna
 * (nunca stacktraces ni SQL al cliente). Todo error queda además en el log del
 * servidor (nunca en la respuesta) para poder investigar incidentes.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final EventoSeguridadService eventos;
    private final ClientIpResolver clientIpResolver;

    public GlobalExceptionHandler(EventoSeguridadService eventos,
                                  ClientIpResolver clientIpResolver) {
        this.eventos = eventos;
        this.clientIpResolver = clientIpResolver;
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiError> credenciales(BadCredentialsException e) {
        return error(HttpStatus.UNAUTHORIZED, "Credenciales inválidas");
    }

    @ExceptionHandler(LockedException.class)
    public ResponseEntity<ApiError> bloqueada(LockedException e) {
        // No distinguir una cuenta inexistente de una inactiva o temporalmente bloqueada:
        // una respuesta/estado diferente permitiría enumerar usernames válidos desde el login.
        return error(HttpStatus.UNAUTHORIZED, "Credenciales inválidas");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> denegado(AccessDeniedException e,
                                                        HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String actor = auth == null || auth.getName() == null ? "anonimo" : auth.getName();
        if (!(e instanceof AuditedAccessDeniedException)) {
            try {
                eventos.accesoDenegado(actor, "Acceso denegado por autorización de método",
                        clientIpResolver.resolver(request), request.getHeader("User-Agent"));
            } catch (RuntimeException auditError) {
                log.warn("No se pudo auditar un acceso denegado a {}", request.getRequestURI());
            }
        }
        return error(HttpStatus.FORBIDDEN, "No tiene permisos para esta operación");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> validacion(MethodArgumentNotValidException e) {
        Map<String, String> porCampo = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(f -> porCampo.putIfAbsent(f.getField(), f.getDefaultMessage()));
        String detalle = porCampo.entrySet().stream()
                .map(c -> c.getKey() + ": " + c.getValue())
                .findFirst().orElse("Datos inválidos");
        return error(HttpStatus.BAD_REQUEST, detalle, porCampo);
    }

    @ExceptionHandler(ReglaNegocioException.class)
    public ResponseEntity<ApiError> regla(ReglaNegocioException e) {
        return error(e instanceof DuplicadoException ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST,
                e.getMessage(), Map.of(e.campo(), e.getMessage()));
    }

    /** @Validated en parámetros sueltos (@RequestParam/@PathVariable), a diferencia de @Valid @RequestBody. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> validacionParametro(ConstraintViolationException e) {
        String detalle = e.getConstraintViolations().stream()
                .findFirst()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .orElse("Datos inválidos");
        return error(HttpStatus.BAD_REQUEST, detalle);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> cuerpoInvalido(HttpMessageNotReadableException e) {
        return error(HttpStatus.BAD_REQUEST, "El cuerpo de la solicitud no es válido");
    }

    /** Parámetros multipart/RequestParam ausentes o con un tipo/enum/fecha que no se puede convertir. */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, MissingServletRequestPartException.class})
    public ResponseEntity<ApiError> parametroSolicitudInvalido(Exception e) {
        return error(HttpStatus.BAD_REQUEST, "Falta un parámetro requerido o su formato no es válido");
    }

    /** Archivo más grande que spring.servlet.multipart.max-file-size — se dispara antes de llegar a FileValidationService. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> archivoDemasiadoGrande(MaxUploadSizeExceededException e) {
        return error(HttpStatus.PAYLOAD_TOO_LARGE, "El archivo supera el tamaño máximo permitido.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> argumento(IllegalArgumentException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiError> noEncontrado(NoSuchElementException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage() != null ? e.getMessage() : "El registro solicitado no existe");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> integridad(DataIntegrityViolationException e) {
        log.warn("Violación de integridad de datos ({})", e.getClass().getSimpleName());
        return error(HttpStatus.CONFLICT, "La operación viola una restricción de datos (registro duplicado o referenciado)");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> general(Exception e) {
        log.error("Error no controlado procesando la solicitud", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno. Contacte al administrador.");
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String mensaje) {
        return error(status, mensaje, Map.of());
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String mensaje, Map<String, String> errores) {
        return ResponseEntity.status(status).body(ApiError.de(status.value(), mensaje, errores));
    }
}
