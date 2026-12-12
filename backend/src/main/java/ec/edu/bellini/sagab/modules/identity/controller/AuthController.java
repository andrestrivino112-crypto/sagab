package ec.edu.bellini.sagab.modules.identity.controller;

import ec.edu.bellini.sagab.modules.identity.dto.request.AuthRequests;
import ec.edu.bellini.sagab.modules.identity.dto.response.AuthResponses;

import ec.edu.bellini.sagab.modules.identity.service.AuthService;
import ec.edu.bellini.sagab.modules.identity.service.TokenCredencialService;
import ec.edu.bellini.sagab.shared.web.ClientIpResolver;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final long RECUPERACION_PUBLICA_MIN_NANOS =
            TimeUnit.MILLISECONDS.toNanos(200);

    private final AuthService authService;
    private final TokenCredencialService credenciales;
    private final ClientIpResolver clientIpResolver;

    public AuthController(AuthService authService, TokenCredencialService credenciales,
                          ClientIpResolver clientIpResolver) {
        this.authService = authService;
        this.credenciales = credenciales;
        this.clientIpResolver = clientIpResolver;
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponses.TokenResponse> login(@Valid @RequestBody AuthRequests.LoginRequest req,
                                                        HttpServletRequest http) {
        return ResponseEntity.ok(authService.login(
                req.usuario(), req.password(),
                clientIpResolver.resolver(http), http.getHeader("User-Agent")));
    }

    /** Respuesta deliberadamente idéntica exista o no la cuenta. */
    @PostMapping("/recuperacion/solicitar")
    public ResponseEntity<Void> solicitarRecuperacion(
            @Valid @RequestBody AuthRequests.SolicitarRecuperacionRequest req) {
        long inicio = System.nanoTime();
        try {
            credenciales.solicitarRecuperacion(req.identificador());
        } finally {
            // La transacción del service ya terminó al volver aquí. Igualar un tiempo mínimo
            // reduce enumeración por latencia sin retener locks/conexiones; el rate limit limita
            // además cuántos workers puede ocupar un origen con estas esperas acotadas.
            esperarHasta(inicio + RECUPERACION_PUBLICA_MIN_NANOS);
        }
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/activacion/completar")
    public ResponseEntity<Void> completarActivacion(
            @Valid @RequestBody AuthRequests.CompletarCredencialRequest req) {
        credenciales.completarActivacion(req.token(), req.claveNueva());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/recuperacion/completar")
    public ResponseEntity<Void> completarRecuperacion(
            @Valid @RequestBody AuthRequests.CompletarCredencialRequest req) {
        credenciales.completarRecuperacion(req.token(), req.claveNueva());
        return ResponseEntity.noContent().build();
    }

    /** Reconstruye la sesión a partir del access token vigente (Authorization: Bearer) — el
     * frontend lo llama al arrancar para no perder la sesión al recargar la página. */
    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public AuthResponses.SesionResponse me(Authentication auth) {
        return authService.me(auth.getName());
    }

    @PostMapping("/cambiar-clave")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AuthResponses.CambiarClaveResponse> cambiarClave(
            @Valid @RequestBody AuthRequests.CambiarClaveRequest req, Authentication auth) {
        return ResponseEntity.ok(authService.cambiarClave(
                auth.getName(), req.claveActual(), req.claveNueva()));
    }

    @PostMapping("/logout")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> logout(Authentication auth, HttpServletRequest http) {
        authService.logout(auth.getName(), clientIpResolver.resolver(http),
                http.getHeader("User-Agent"));
        return ResponseEntity.noContent().build();
    }

    private void esperarHasta(long instanteObjetivo) {
        long restante;
        while ((restante = instanteObjetivo - System.nanoTime()) > 0) {
            LockSupport.parkNanos(restante);
            if (Thread.currentThread().isInterrupted()) return;
        }
    }
}
