package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.identity.event.TokenCredencialEmitidoEvent;

import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.identity.repository.TokenCredencialRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.NoSuchElementException;

/** Emite y consume enlaces de credenciales opacos, de un solo uso y almacenados solo como hash. */
@Service
public class TokenCredencialService {

    private static final int BYTES_TOKEN = 32;
    private static final String ERROR_TOKEN = "El enlace no es válido o ya expiró";

    private final TokenCredencialRepository tokens;
    private final UsuarioRepository usuarios;
    private final EstudianteRepository estudiantes;
    private final PasswordEncoder encoder;
    private final PasswordPolicyService politicaClaves;
    private final ApplicationEventPublisher eventos;
    private final Duration vigenciaActivacion;
    private final Duration vigenciaRecuperacion;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public TokenCredencialService(TokenCredencialRepository tokens,
                                  UsuarioRepository usuarios,
                                  EstudianteRepository estudiantes,
                                  PasswordEncoder encoder,
                                  PasswordPolicyService politicaClaves,
                                  ApplicationEventPublisher eventos,
                                  @Value("${sagab.invitaciones.activacion-horas:24}")
                                  long activacionHoras,
                                  @Value("${sagab.invitaciones.recuperacion-minutos:30}")
                                  long recuperacionMinutos) {
        this.tokens = tokens;
        this.usuarios = usuarios;
        this.estudiantes = estudiantes;
        this.encoder = encoder;
        this.politicaClaves = politicaClaves;
        this.eventos = eventos;
        if (activacionHoras < 1 || activacionHoras > 168) {
            throw new IllegalArgumentException(
                    "La vigencia de activación debe estar entre 1 y 168 horas");
        }
        if (recuperacionMinutos < 5 || recuperacionMinutos > 120) {
            throw new IllegalArgumentException(
                    "La vigencia de recuperación debe estar entre 5 y 120 minutos");
        }
        this.vigenciaActivacion = Duration.ofHours(activacionHoras);
        this.vigenciaRecuperacion = Duration.ofMinutes(recuperacionMinutos);
    }

    /** Constructor estable para pruebas unitarias sin depender del Environment de Spring. */
    TokenCredencialService(TokenCredencialRepository tokens,
                           UsuarioRepository usuarios,
                           EstudianteRepository estudiantes,
                           PasswordEncoder encoder,
                           PasswordPolicyService politicaClaves,
                           ApplicationEventPublisher eventos) {
        this(tokens, usuarios, estudiantes, encoder, politicaClaves, eventos, 24, 30);
    }

    /** Hash de una clave aleatoria que nunca se comunica a nadie. Sirve para que una cuenta
     * pendiente o recién restablecida no conserve una contraseña previsible. */
    public String generarHashNoUtilizable() {
        return encoder.encode(generarToken());
    }

    @Transactional
    public CredencialEmitida emitirActivacion(Usuario usuario, String destinatario, Usuario creadoPor) {
        return emitir(usuario, TokenCredencial.Tipo.ACTIVACION, destinatario, creadoPor,
                vigenciaActivacion, null);
    }

    /** Activación originada por matrícula. El código y el usuario solo viajan en memoria para
     * construir el correo; el token persistido conserva únicamente su hash. */
    @Transactional
    public CredencialEmitida emitirActivacionMatricula(Usuario usuario, String destinatario,
                                                       String codigoMatricula, Usuario creadoPor) {
        String codigo = codigoMatricula == null ? "" : codigoMatricula.trim();
        if (!codigo.matches("EST-\\d{4,12}")) {
            throw new IllegalArgumentException("El código de matrícula no es válido");
        }
        return emitir(usuario, TokenCredencial.Tipo.ACTIVACION, destinatario, creadoPor,
                vigenciaActivacion, codigo);
    }

    @Transactional
    public CredencialEmitida reenviarActivacion(Usuario usuario, Usuario creadoPor) {
        String destinatario = destinatarioCredencial(usuario);
        if (destinatario == null) {
            throw new IllegalArgumentException(
                    "La cuenta no tiene un correo de recuperación disponible");
        }
        return emitir(usuario, TokenCredencial.Tipo.ACTIVACION, destinatario, creadoPor,
                vigenciaActivacion, null);
    }

    @Transactional(readOnly = true)
    public boolean tieneActivacionPendiente(Usuario usuario) {
        return usuario != null && usuario.getId() != null
                && tokens.existsByUsuarioIdAndTipoAndUsadoEnIsNullAndRevocadoEnIsNull(
                        usuario.getId(), TokenCredencial.Tipo.ACTIVACION);
    }

    @Transactional
    public CredencialEmitida emitirRecuperacion(Usuario usuario, Usuario creadoPor) {
        String destinatario = destinatarioCredencial(usuario);
        if (destinatario == null) {
            throw new IllegalArgumentException(
                    "La cuenta no tiene un correo de recuperación disponible");
        }
        return emitir(usuario, TokenCredencial.Tipo.RECUPERACION, destinatario, creadoPor,
                vigenciaRecuperacion, null);
    }

    /** Siempre termina sin indicar si la cuenta existe, está activa o tiene correo configurado. */
    @Transactional
    public void solicitarRecuperacion(String identificador) {
        if (identificador == null || identificador.isBlank()) return;
        usuarios.findByIdentificadorForUpdate(identificador.trim()).ifPresent(usuario -> {
            if (usuario.getEstado() != Usuario.EstadoUsuario.ACTIVO) return;
            String destinatario = destinatarioCredencial(usuario);
            if (destinatario == null) return;
            emitir(usuario, TokenCredencial.Tipo.RECUPERACION, destinatario, null,
                    vigenciaRecuperacion, null);
        });
    }

    @Transactional
    public void completarActivacion(String token, String claveNueva) {
        completar(token, claveNueva, TokenCredencial.Tipo.ACTIVACION);
    }

    @Transactional
    public void completarRecuperacion(String token, String claveNueva) {
        completar(token, claveNueva, TokenCredencial.Tipo.RECUPERACION);
    }

    private void completar(String tokenClaro, String claveNueva, TokenCredencial.Tipo tipoEsperado) {
        validarFormaToken(tokenClaro);
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        String tokenHash = hash(tokenClaro);
        Long idUsuario = tokens.findUsuarioIdByTokenHash(tokenHash)
                .orElseThrow(() -> new NoSuchElementException(ERROR_TOKEN));
        Usuario usuario = usuarios.findByIdForUpdate(idUsuario)
                .orElseThrow(() -> new NoSuchElementException(ERROR_TOKEN));
        // Orden global de locks: usuario y después token. Evita interbloqueos con
        // deshabilitación/restablecimiento mientras conserva consumo atómico de un solo uso.
        TokenCredencial token = tokens.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new NoSuchElementException(ERROR_TOKEN));
        if (token.getTipo() != tipoEsperado
                || !token.getUsuario().getId().equals(usuario.getId())
                || token.getUsadoEn() != null
                || token.getRevocadoEn() != null
                || !token.getExpiraEn().isAfter(ahora)
                || usuario.getEliminadaEn() != null) {
            throw new NoSuchElementException(ERROR_TOKEN);
        }

        String normalizada = politicaClaves.validarYNormalizar(claveNueva, usuario);
        usuario.setHashPassword(encoder.encode(normalizada));
        usuario.setDebeCambiarClave(false);
        usuario.setIntentosFallidos((short) 0);
        usuario.setBloqueadoHasta(null);
        if (tipoEsperado == TokenCredencial.Tipo.ACTIVACION) {
            usuario.setEstado(Usuario.EstadoUsuario.ACTIVO);
        }
        usuario.setAuthVersion(Math.addExact(usuario.getAuthVersion(), 1));
        usuarios.revocarRefreshTokens(usuario.getId());
        usuarios.saveAndFlush(usuario);

        token.setUsadoEn(ahora);
        tokens.saveAndFlush(token);
    }

    @Transactional
    public void revocarVigentes(Usuario usuario) {
        if (usuario == null || usuario.getId() == null) return;
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        tokens.revocarVigentes(usuario.getId(), TokenCredencial.Tipo.ACTIVACION, ahora);
        tokens.revocarVigentes(usuario.getId(), TokenCredencial.Tipo.RECUPERACION, ahora);
    }

    private CredencialEmitida emitir(Usuario usuario, TokenCredencial.Tipo tipo, String destinatario,
                                     Usuario creadoPor, Duration vigencia,
                                     String codigoMatricula) {
        if (usuario == null || usuario.getId() == null) {
            throw new IllegalArgumentException("La cuenta debe estar guardada antes de emitir el enlace");
        }
        String destino = normalizarCorreo(destinatario);
        if (destino == null) {
            throw new IllegalArgumentException("La cuenta no tiene un correo de recuperación disponible");
        }

        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        tokens.revocarVigentes(usuario.getId(), tipo, ahora);

        String tokenClaro = generarToken();
        TokenCredencial entidad = new TokenCredencial();
        entidad.setUsuario(usuario);
        entidad.setTipo(tipo);
        entidad.setTokenHash(hash(tokenClaro));
        entidad.setExpiraEn(ahora.plus(vigencia));
        entidad.setCreadoPor(creadoPor);
        entidad.setDestinoEnmascarado(enmascarar(destino));
        entidad.setEnvioEstado("PENDIENTE");
        entidad = tokens.saveAndFlush(entidad);

        eventos.publishEvent(new TokenCredencialEmitidoEvent(
                entidad.getId(), tipo, tokenClaro, destino, codigoMatricula,
                codigoMatricula == null ? null : usuario.getUsername()));
        return new CredencialEmitida(tipo, tokenClaro);
    }

    private String destinatarioCredencial(Usuario usuario) {
        Estudiante estudiante = estudiantes.findByUsuarioId(usuario.getId()).orElse(null);
        if (estudiante != null) {
            return normalizarCorreo(estudiante.getRepresentanteEmail());
        }
        return normalizarCorreo(usuario.getEmail());
    }

    private String normalizarCorreo(String correo) {
        if (correo == null || correo.isBlank()) return null;
        return correo.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private String enmascarar(String correo) {
        int arroba = correo.indexOf('@');
        if (arroba <= 0 || arroba == correo.length() - 1) return "***";
        String local = correo.substring(0, arroba);
        String visible = local.substring(0, 1);
        return visible + "***@" + correo.substring(arroba + 1);
    }

    private String generarToken() {
        byte[] bytes = new byte[BYTES_TOKEN];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void validarFormaToken(String token) {
        // Emisión web: Base64URL de 32 bytes (43 chars). El bootstrap operativo usa
        // representación hexadecimal de los mismos 32 bytes (64 chars).
        if (token == null || !(token.matches("[A-Za-z0-9_-]{43}")
                || token.matches("[0-9a-f]{64}"))) {
            throw new NoSuchElementException(ERROR_TOKEN);
        }
    }

    private String hash(String valor) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(valor.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no está disponible", e);
        }
    }

    /** El valor claro solo puede viajar en la respuesta administrativa del modo local o en SMTP. */
    public record CredencialEmitida(TokenCredencial.Tipo tipo, String token) {}
}
