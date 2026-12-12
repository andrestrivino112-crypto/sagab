package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.audit.service.EventoSeguridadService;

import ec.edu.bellini.sagab.modules.identity.entity.Rol;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;

class AuthServiceSecurityTest {

    private UsuarioRepository usuarios;
    private JwtService jwt;
    private EventoSeguridadService eventos;
    private BCryptPasswordEncoder encoder;
    private AuthService service;

    @BeforeEach
    void setUp() {
        usuarios = mock(UsuarioRepository.class);
        jwt = mock(JwtService.class);
        eventos = mock(EventoSeguridadService.class);
        encoder = new BCryptPasswordEncoder(4);
        service = new AuthService(usuarios, encoder, jwt, eventos,
                new PasswordPolicyService(), 5, 20, 30);
    }

    @Test
    void cuentaInactivaNoPuedeIniciarSesion() {
        Usuario cuenta = cuenta(9L, Usuario.EstadoUsuario.INACTIVO, "Clave-prueba-1");
        when(usuarios.findByUsernameForUpdate(cuenta.getUsername())).thenReturn(Optional.of(cuenta));

        assertThrows(LockedException.class, () ->
                service.login(cuenta.getUsername(), "Clave-prueba-1", "127.0.0.1", "JUnit"));

        verify(eventos).loginFallido(cuenta.getUsername(), "Cuenta INACTIVO", "127.0.0.1", "JUnit");
    }

    @Test
    void usuarioInexistenteEjecutaBcryptDummyAntesDeResponderGenerico() {
        PasswordEncoder encoderMock = mock(PasswordEncoder.class);
        AuthService servicio = new AuthService(usuarios, encoderMock, jwt, eventos,
                new PasswordPolicyService(), 5, 20, 30);
        when(usuarios.findByUsernameForUpdate("nadie")).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class,
                () -> servicio.login("nadie", "secreto", "127.0.0.1", "JUnit"));

        verify(encoderMock).matches(eq("secreto"), anyString());
    }

    @Test
    void cuentaPendienteNoAceptaLaAntiguaClaveInicial() {
        Usuario cuenta = cuenta(9L, Usuario.EstadoUsuario.ACTIVO, "1710034065");
        cuenta.setCedula("1710034065");
        cuenta.setDebeCambiarClave(true);
        when(usuarios.findByUsernameForUpdate(cuenta.getUsername())).thenReturn(Optional.of(cuenta));

        assertThrows(LockedException.class, () ->
                service.login(cuenta.getUsername(), "1710034065", "127.0.0.1", "JUnit"));
    }

    @Test
    void falloDeClaveActualizaIntentosYEstaConfiguradoParaNoHacerRollback() throws Exception {
        Usuario cuenta = cuenta(9L, Usuario.EstadoUsuario.ACTIVO, "Clave-correcta-1");
        when(usuarios.findByUsernameForUpdate(cuenta.getUsername())).thenReturn(Optional.of(cuenta));

        assertThrows(BadCredentialsException.class, () ->
                service.login(cuenta.getUsername(), "Clave-incorrecta-1", "127.0.0.1", "JUnit"));

        assertEquals(1, cuenta.getIntentosFallidos());
        verify(usuarios).save(cuenta);
        verify(eventos).loginFallido(cuenta.getUsername(), "Contraseña incorrecta", "127.0.0.1", "JUnit");

        Method login = AuthService.class.getMethod("login", String.class, String.class,
                String.class, String.class);
        Transactional tx = login.getAnnotation(Transactional.class);
        assertTrue(Arrays.asList(tx.noRollbackFor()).contains(BadCredentialsException.class));
        assertTrue(Arrays.asList(tx.noRollbackFor()).contains(LockedException.class));
    }

    @Test
    void cambioObligatorioRotaVersionRevocaSesionesYLaClaveAnteriorDejaDeServir() {
        String claveAnterior = "Temporal-prueba-1";
        String claveNueva = "Horizonte verde único #2049";
        Usuario cuenta = cuenta(9L, Usuario.EstadoUsuario.ACTIVO, claveAnterior);
        cuenta.setDebeCambiarClave(true);
        cuenta.setAuthVersion(4);
        when(usuarios.findByEmailForUpdate(cuenta.getEmail())).thenReturn(Optional.of(cuenta));
        when(jwt.generarAccessToken(cuenta)).thenReturn("token-renovado");

        var respuesta = service.cambiarClave(cuenta.getEmail(), claveAnterior, claveNueva);

        assertAll(
                () -> assertEquals("token-renovado", respuesta.accessToken()),
                () -> assertFalse(cuenta.isDebeCambiarClave()),
                () -> assertEquals(5, cuenta.getAuthVersion()),
                () -> assertTrue(encoder.matches(claveNueva, cuenta.getHashPassword())),
                () -> assertFalse(encoder.matches(claveAnterior, cuenta.getHashPassword())));
        verify(usuarios).revocarRefreshTokens(cuenta.getId());
        verify(usuarios).saveAndFlush(cuenta);
    }

    @Test
    void loginOrdenaRolesConPrioridadEstableParaElCliente() {
        Usuario cuenta = cuenta(9L, Usuario.EstadoUsuario.ACTIVO, "Clave-prueba-1");
        Rol docente = mock(Rol.class);
        when(docente.getCodigo()).thenReturn("DOCENTE");
        Rol admin = mock(Rol.class);
        when(admin.getCodigo()).thenReturn("ADMIN");
        cuenta.setRoles(new HashSet<>(Set.of(docente, admin)));
        when(usuarios.findByUsernameForUpdate(cuenta.getUsername())).thenReturn(Optional.of(cuenta));
        when(jwt.generarAccessToken(cuenta)).thenReturn("token");

        var respuesta = service.login(cuenta.getUsername(), "Clave-prueba-1", "127.0.0.1", "JUnit");

        assertEquals(List.of("ADMIN", "DOCENTE"), respuesta.roles());
    }

    @Test
    void loginNormalizaUnicodeANfcAntesDeVerificarElHash() {
        String nfc = "Frase café muy segura #2026";
        String nfd = Normalizer.normalize(nfc, Normalizer.Form.NFD);
        Usuario cuenta = cuenta(10L, Usuario.EstadoUsuario.ACTIVO, nfc);
        when(usuarios.findByUsernameForUpdate(cuenta.getUsername())).thenReturn(Optional.of(cuenta));
        when(jwt.generarAccessToken(cuenta)).thenReturn("token");

        var respuesta = service.login(cuenta.getUsername(), nfd, "127.0.0.1", "JUnit");

        assertEquals("token", respuesta.accessToken());
    }

    @Test
    void logoutRotaVersionYRevocaTodosLosRefreshTokens() {
        Usuario cuenta = cuenta(12L, Usuario.EstadoUsuario.ACTIVO, "Clave-prueba-1");
        cuenta.setAuthVersion(6);
        when(usuarios.findByEmailForUpdate(cuenta.getEmail())).thenReturn(Optional.of(cuenta));

        service.logout(cuenta.getEmail(), "127.0.0.1", "JUnit");

        assertEquals(7, cuenta.getAuthVersion());
        verify(usuarios).revocarRefreshTokens(12L);
        verify(usuarios).saveAndFlush(cuenta);
        verify(eventos).logout(cuenta.getEmail(), "127.0.0.1", "JUnit");
    }

    @Test
    void falloDeAuditoriaNoImpideLaRevocacionDelLogout() {
        Usuario cuenta = cuenta(13L, Usuario.EstadoUsuario.ACTIVO, "Clave-prueba-1");
        cuenta.setAuthVersion(2);
        when(usuarios.findByEmailForUpdate(cuenta.getEmail())).thenReturn(Optional.of(cuenta));
        doThrow(new IllegalStateException("auditoría no disponible"))
                .when(eventos).logout(cuenta.getEmail(), "127.0.0.1", "JUnit");

        service.logout(cuenta.getEmail(), "127.0.0.1", "JUnit");

        assertEquals(3, cuenta.getAuthVersion());
        verify(usuarios).revocarRefreshTokens(13L);
        verify(usuarios).saveAndFlush(cuenta);
    }

    private Usuario cuenta(Long id, Usuario.EstadoUsuario estado, String clave) {
        Rol rol = mock(Rol.class);
        when(rol.getCodigo()).thenReturn("SUPER_ADMIN");
        Usuario cuenta = new Usuario();
        cuenta.setId(id);
        cuenta.setUsername("cuenta-prueba");
        cuenta.setEmail("cuenta-prueba@bellini.edu.ec");
        cuenta.setNombres("Cuenta");
        cuenta.setApellidos("Prueba");
        cuenta.setEstado(estado);
        cuenta.setHashPassword(encoder.encode(clave));
        cuenta.setDebeCambiarClave(false);
        cuenta.setRoles(Set.of(rol));
        return cuenta;
    }
}
