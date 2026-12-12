package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.identity.event.TokenCredencialEmitidoEvent;

import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.identity.repository.TokenCredencialRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;

class TokenCredencialServiceTest {

    private TokenCredencialRepository tokens;
    private UsuarioRepository usuarios;
    private EstudianteRepository estudiantes;
    private PasswordEncoder encoder;
    private ApplicationEventPublisher publisher;
    private TokenCredencialService service;

    @BeforeEach
    void setUp() {
        tokens = mock(TokenCredencialRepository.class);
        usuarios = mock(UsuarioRepository.class);
        estudiantes = mock(EstudianteRepository.class);
        encoder = mock(PasswordEncoder.class);
        publisher = mock(ApplicationEventPublisher.class);
        service = new TokenCredencialService(tokens, usuarios, estudiantes, encoder,
                new PasswordPolicyService(), publisher);
        when(tokens.saveAndFlush(any(TokenCredencial.class))).thenAnswer(invocacion -> {
            TokenCredencial token = invocacion.getArgument(0);
            token.setId(91L);
            return token;
        });
    }

    @Test
    void activacionPersisteSoloSha256AleatorioYVenceEnVeinticuatroHoras() throws Exception {
        Usuario usuario = usuario(7L, Usuario.EstadoUsuario.INACTIVO);
        OffsetDateTime antes = OffsetDateTime.now();

        service.emitirActivacion(usuario, "Persona@Example.com", null);

        var tokenCaptor = org.mockito.ArgumentCaptor.forClass(TokenCredencial.class);
        verify(tokens).saveAndFlush(tokenCaptor.capture());
        TokenCredencial persistido = tokenCaptor.getValue();
        var eventoCaptor = org.mockito.ArgumentCaptor.forClass(TokenCredencialEmitidoEvent.class);
        verify(publisher).publishEvent(eventoCaptor.capture());
        TokenCredencialEmitidoEvent evento = eventoCaptor.getValue();

        assertEquals(43, evento.token().length());
        assertEquals(64, persistido.getTokenHash().length());
        assertEquals(sha256(evento.token()), persistido.getTokenHash());
        assertNotEquals(evento.token(), persistido.getTokenHash());
        assertEquals("p***@example.com", persistido.getDestinoEnmascarado());
        assertEquals("persona@example.com", evento.destinatario());
        Duration vigencia = Duration.between(antes, persistido.getExpiraEn());
        assertTrue(vigencia.compareTo(Duration.ofHours(23).plusMinutes(59)) >= 0);
        assertTrue(vigencia.compareTo(Duration.ofHours(24).plusMinutes(1)) <= 0);
        verify(tokens).revocarVigentes(eq(usuario.getId()),
                eq(TokenCredencial.Tipo.ACTIVACION),
                org.mockito.ArgumentMatchers.any(OffsetDateTime.class));
    }

    @Test
    void recuperacionDeEstudianteSeEntregaSoloAlCorreoDelRepresentante() {
        Usuario usuario = usuario(8L, Usuario.EstadoUsuario.ACTIVO);
        Estudiante estudiante = new Estudiante();
        estudiante.setRepresentanteEmail("Familia@Example.com");
        when(estudiantes.findByUsuarioId(8L)).thenReturn(Optional.of(estudiante));
        OffsetDateTime antes = OffsetDateTime.now();

        service.emitirRecuperacion(usuario, null);

        var tokenCaptor = org.mockito.ArgumentCaptor.forClass(TokenCredencial.class);
        verify(tokens).saveAndFlush(tokenCaptor.capture());
        var eventoCaptor = org.mockito.ArgumentCaptor.forClass(TokenCredencialEmitidoEvent.class);
        verify(publisher).publishEvent(eventoCaptor.capture());
        assertEquals("familia@example.com", eventoCaptor.getValue().destinatario());
        assertEquals(TokenCredencial.Tipo.RECUPERACION, eventoCaptor.getValue().tipo());
        Duration vigencia = Duration.between(antes, tokenCaptor.getValue().getExpiraEn());
        assertTrue(vigencia.compareTo(Duration.ofMinutes(29).plusSeconds(50)) >= 0);
        assertTrue(vigencia.compareTo(Duration.ofMinutes(30).plusSeconds(10)) <= 0);
    }

    @Test
    void respetaVigenciasConfigurablesYRechazaValoresPeligrosos() {
        Usuario usuario = usuario(18L, Usuario.EstadoUsuario.INACTIVO);
        TokenCredencialService configurable = new TokenCredencialService(
                tokens, usuarios, estudiantes, encoder, new PasswordPolicyService(), publisher,
                48, 45);
        OffsetDateTime antes = OffsetDateTime.now();

        configurable.emitirActivacion(usuario, "persona@example.com", null);

        var captor = org.mockito.ArgumentCaptor.forClass(TokenCredencial.class);
        verify(tokens).saveAndFlush(captor.capture());
        Duration vigencia = Duration.between(antes, captor.getValue().getExpiraEn());
        assertTrue(vigencia.compareTo(Duration.ofHours(47).plusMinutes(59)) >= 0);
        assertTrue(vigencia.compareTo(Duration.ofHours(48).plusMinutes(1)) <= 0);

        assertThrows(IllegalArgumentException.class, () -> new TokenCredencialService(
                tokens, usuarios, estudiantes, encoder, new PasswordPolicyService(), publisher,
                0, 30));
        assertThrows(IllegalArgumentException.class, () -> new TokenCredencialService(
                tokens, usuarios, estudiantes, encoder, new PasswordPolicyService(), publisher,
                24, 121));
    }

    @Test
    void solicitudPublicaEsGenericaParaIdentificadorInexistente() {
        when(usuarios.findByIdentificadorForUpdate("nadie@example.com"))
                .thenReturn(Optional.empty());

        assertDoesNotThrow(() -> service.solicitarRecuperacion("nadie@example.com"));

        verify(publisher, never()).publishEvent(any());
        verify(tokens, never()).saveAndFlush(any());
    }

    @Test
    void consumeActivacionUnaSolaVezActivaCuentaYRotaSesiones() throws Exception {
        // El bootstrap administrativo entrega 32 bytes como hex; el endpoint acepta ambos
        // formatos seguros (hex y Base64URL) sin alterar el hash persistido.
        String tokenClaro = "a".repeat(64);
        Usuario usuario = usuario(9L, Usuario.EstadoUsuario.INACTIVO);
        usuario.setDebeCambiarClave(true);
        usuario.setAuthVersion(4);
        TokenCredencial token = token(usuario, TokenCredencial.Tipo.ACTIVACION,
                OffsetDateTime.now().plusHours(1));
        prepararConsumo(tokenClaro, usuario, token);
        when(encoder.encode(anyString())).thenReturn("hash-nueva-frase");

        service.completarActivacion(tokenClaro, "Una frase extensa y única #47");

        assertNotNull(token.getUsadoEn());
        assertEquals(Usuario.EstadoUsuario.ACTIVO, usuario.getEstado());
        assertFalse(usuario.isDebeCambiarClave());
        assertEquals(5, usuario.getAuthVersion());
        assertEquals("hash-nueva-frase", usuario.getHashPassword());
        verify(usuarios).revocarRefreshTokens(9L);
        verify(usuarios).saveAndFlush(usuario);
        verify(tokens).saveAndFlush(token);
    }

    @Test
    void rechazaReutilizacionExpiracionYTipoIncorrectoConElMismoMensaje() throws Exception {
        String tokenClaro = "B".repeat(43);
        Usuario usuario = usuario(10L, Usuario.EstadoUsuario.ACTIVO);
        TokenCredencial usado = token(usuario, TokenCredencial.Tipo.RECUPERACION,
                OffsetDateTime.now().plusMinutes(5));
        usado.setUsadoEn(OffsetDateTime.now());
        prepararConsumo(tokenClaro, usuario, usado);

        NoSuchElementException reutilizado = assertThrows(NoSuchElementException.class,
                () -> service.completarRecuperacion(tokenClaro,
                        "Otra frase extensa y única #58"));

        assertEquals("El enlace no es válido o ya expiró", reutilizado.getMessage());
        verify(encoder, never()).encode(anyString());

        String expiradoClaro = "C".repeat(43);
        TokenCredencial expirado = token(usuario, TokenCredencial.Tipo.RECUPERACION,
                OffsetDateTime.now().minusSeconds(1));
        prepararConsumo(expiradoClaro, usuario, expirado);
        NoSuchElementException vencido = assertThrows(NoSuchElementException.class,
                () -> service.completarRecuperacion(expiradoClaro,
                        "Otra frase extensa y única #58"));
        assertEquals(reutilizado.getMessage(), vencido.getMessage());

        String tipoClaro = "D".repeat(43);
        TokenCredencial tipo = token(usuario, TokenCredencial.Tipo.ACTIVACION,
                OffsetDateTime.now().plusMinutes(5));
        prepararConsumo(tipoClaro, usuario, tipo);
        NoSuchElementException incorrecto = assertThrows(NoSuchElementException.class,
                () -> service.completarRecuperacion(tipoClaro,
                        "Otra frase extensa y única #58"));
        assertEquals(reutilizado.getMessage(), incorrecto.getMessage());
    }

    @Test
    void recuperacionNoReactivaUnaCuentaDeshabilitadaIntencionalmente() throws Exception {
        String tokenClaro = "E".repeat(43);
        Usuario usuario = usuario(11L, Usuario.EstadoUsuario.INACTIVO);
        TokenCredencial token = token(usuario, TokenCredencial.Tipo.RECUPERACION,
                OffsetDateTime.now().plusMinutes(5));
        prepararConsumo(tokenClaro, usuario, token);
        when(encoder.encode(anyString())).thenReturn("hash-nuevo");

        service.completarRecuperacion(tokenClaro, "Frase nueva deliberada y segura #93");

        assertEquals(Usuario.EstadoUsuario.INACTIVO, usuario.getEstado());
        assertEquals("hash-nuevo", usuario.getHashPassword());
    }

    @Test
    void repositorioDeclaraLockPesimistaParaElConsumoConcurrente() throws Exception {
        Lock lock = TokenCredencialRepository.class
                .getMethod("findByTokenHashForUpdate", String.class)
                .getAnnotation(Lock.class);
        assertNotNull(lock);
        assertEquals(LockModeType.PESSIMISTIC_WRITE, lock.value());
    }

    private void prepararConsumo(String claro, Usuario usuario, TokenCredencial token)
            throws Exception {
        String hash = sha256(claro);
        when(tokens.findUsuarioIdByTokenHash(hash)).thenReturn(Optional.of(usuario.getId()));
        when(usuarios.findByIdForUpdate(usuario.getId())).thenReturn(Optional.of(usuario));
        when(tokens.findByTokenHashForUpdate(hash)).thenReturn(Optional.of(token));
    }

    private TokenCredencial token(Usuario usuario, TokenCredencial.Tipo tipo,
                                   OffsetDateTime expira) {
        TokenCredencial token = new TokenCredencial();
        token.setId(91L);
        token.setUsuario(usuario);
        token.setTipo(tipo);
        token.setExpiraEn(expira);
        return token;
    }

    private Usuario usuario(Long id, Usuario.EstadoUsuario estado) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setUsername("persona" + id);
        usuario.setEmail("persona" + id + "@bellini.edu.ec");
        usuario.setNombres("Nombre Seguro");
        usuario.setApellidos("Apellido Distinto");
        usuario.setCedula("1710034065");
        usuario.setEstado(estado);
        return usuario;
    }

    private String sha256(String valor) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(valor.getBytes(StandardCharsets.US_ASCII)));
    }
}
