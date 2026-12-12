package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.identity.dto.response.AuthResponses;

import ec.edu.bellini.sagab.modules.audit.service.EventoSeguridadService;


import ec.edu.bellini.sagab.modules.identity.entity.Rol;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;

/**
 * Autenticación con protección contra fuerza bruta:
 * tras N intentos fallidos la cuenta se bloquea temporalmente y el
 * evento queda registrado en auditoria.evento_seguridad.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /** Mismo costo que BCrypt de producción. Nunca corresponde a una cuenta real. */
    private static final String HASH_DUMMY =
            "$2y$12$03EinaixevgjAAA3zQZRAetV9cvJn6DXrD3rpAbRb0o1jPP/573Gm";

    private static final List<String> PRIORIDAD_ROLES = List.of(
            "SUPER_ADMIN", "ADMIN", "AUDITOR", "DECE", "DOCENTE", "REPRESENTANTE", "ESTUDIANTE");

    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final EventoSeguridadService eventos;
    private final PasswordPolicyService politicaClaves;
    private final int maxIntentos;
    private final int minutosBloqueo;
    private final long minutosAcceso;

    public AuthService(UsuarioRepository usuarios, PasswordEncoder encoder, JwtService jwt,
                       EventoSeguridadService eventos, PasswordPolicyService politicaClaves,
                       @Value("${sagab.seguridad.max-intentos-fallidos}") int maxIntentos,
                       @Value("${sagab.seguridad.minutos-bloqueo}") int minutosBloqueo,
                       @Value("${sagab.jwt.access-minutes}") long minutosAcceso) {
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.jwt = jwt;
        this.eventos = eventos;
        this.politicaClaves = politicaClaves;
        this.maxIntentos = maxIntentos;
        this.minutosBloqueo = minutosBloqueo;
        this.minutosAcceso = minutosAcceso;
    }

    @Transactional(noRollbackFor = {BadCredentialsException.class, LockedException.class})
    public AuthResponses.TokenResponse login(String usuario, String password, String ip, String userAgent) {
        String passwordNfc = Normalizer.normalize(password, Normalizer.Form.NFC);
        Usuario u = usuarios.findByUsernameForUpdate(usuario.trim()).orElse(null);
        if (u == null) {
            // Mantiene un costo BCrypt comparable y reduce la enumeración por tiempo.
            encoder.matches(passwordNfc, HASH_DUMMY);
            eventos.loginFallido(usuario, "Usuario inexistente", ip, userAgent);
            throw new BadCredentialsException("Credenciales inválidas");
        }

        if (u.getEstado() != Usuario.EstadoUsuario.ACTIVO) {
            encoder.matches(passwordNfc, HASH_DUMMY);
            eventos.loginFallido(usuario, "Cuenta " + u.getEstado(), ip, userAgent);
            throw new LockedException("Credenciales inválidas");
        }
        if (u.getBloqueadoHasta() != null && u.getBloqueadoHasta().isAfter(OffsetDateTime.now())) {
            encoder.matches(passwordNfc, HASH_DUMMY);
            eventos.loginFallido(usuario, "Cuenta bloqueada temporalmente", ip, userAgent);
            throw new LockedException("Credenciales inválidas");
        }
        // Las cuentas heredadas con clave inicial deben pasar por activación/recuperación;
        // no se vuelve a aceptar una contraseña temporal basada en datos personales.
        if (u.isDebeCambiarClave()) {
            encoder.matches(passwordNfc, HASH_DUMMY);
            eventos.loginFallido(usuario, "Cuenta pendiente de establecer contraseña", ip, userAgent);
            throw new LockedException("Credenciales inválidas");
        }

        if (!encoder.matches(passwordNfc, u.getHashPassword())) {
            u.setIntentosFallidos((short) (u.getIntentosFallidos() + 1));
            if (u.getIntentosFallidos() >= maxIntentos) {
                u.setBloqueadoHasta(OffsetDateTime.now().plusMinutes(minutosBloqueo));
                u.setIntentosFallidos((short) 0);
            }
            usuarios.save(u);
            eventos.loginFallido(usuario, "Contraseña incorrecta", ip, userAgent);
            throw new BadCredentialsException("Credenciales inválidas");
        }

        u.setIntentosFallidos((short) 0);
        u.setBloqueadoHasta(null);
        u.setUltimoAcceso(OffsetDateTime.now());
        usuarios.save(u);
        eventos.loginExitoso(u.getEmail(), ip, userAgent);

        return new AuthResponses.TokenResponse(
                jwt.generarAccessToken(u), "Bearer", minutosAcceso,
                u.nombreCompleto(),
                rolesOrdenados(u),
                u.isDebeCambiarClave());
    }

    /** Reconstruye los datos de sesión a partir de un access token ya válido (JwtAuthFilter ya
     * autenticó la petición) — usado al recargar la página para no perder la sesión. */
    @Transactional(readOnly = true)
    public AuthResponses.SesionResponse me(String email) {
        Usuario u = usuarios.findByEmail(email).orElseThrow();
        return new AuthResponses.SesionResponse(
                u.nombreCompleto(), rolesOrdenados(u), u.isDebeCambiarClave());
    }

    /** Cambio de contraseña por el propio usuario (incluye el cambio obligatorio en el primer login). */
    @Transactional
    public AuthResponses.CambiarClaveResponse cambiarClave(String email, String claveActual, String claveNueva) {
        Usuario u = usuarios.findByEmailForUpdate(email).orElseThrow();
        if (!encoder.matches(Normalizer.normalize(claveActual, Normalizer.Form.NFC),
                u.getHashPassword())) {
            throw new BadCredentialsException("La contraseña actual no es correcta");
        }
        String normalizada = politicaClaves.validarYNormalizar(claveNueva, u);
        u.setHashPassword(encoder.encode(normalizada));
        u.setDebeCambiarClave(false);
        u.setAuthVersion(Math.addExact(u.getAuthVersion(), 1));
        usuarios.revocarRefreshTokens(u.getId());
        usuarios.saveAndFlush(u);
        return new AuthResponses.CambiarClaveResponse(jwt.generarAccessToken(u));
    }

    /** Invalida inmediatamente el bearer actual y cualquier refresh token de la cuenta. */
    @Transactional
    public void logout(String email, String ip, String userAgent) {
        Usuario u = usuarios.findByEmailForUpdate(email).orElseThrow();
        u.setAuthVersion(Math.addExact(u.getAuthVersion(), 1));
        usuarios.revocarRefreshTokens(u.getId());
        usuarios.saveAndFlush(u);
        try {
            eventos.logout(u.getEmail(), ip, userAgent);
        } catch (RuntimeException auditError) {
            // Una caída de la bitácora no debe dejar vigente una sesión que el usuario cerró.
            log.warn("No se pudo registrar un cierre de sesión");
        }
    }

    private List<String> rolesOrdenados(Usuario usuario) {
        return usuario.getRoles().stream().map(Rol::getCodigo)
                .sorted(Comparator.<String>comparingInt(codigo -> {
                    int posicion = PRIORIDAD_ROLES.indexOf(codigo);
                    return posicion >= 0 ? posicion : PRIORIDAD_ROLES.size();
                }).thenComparing(Comparator.naturalOrder()))
                .toList();
    }
}
