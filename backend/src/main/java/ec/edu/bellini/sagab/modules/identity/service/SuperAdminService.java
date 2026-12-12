package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.identity.dto.response.SuperAdminResponses;

import ec.edu.bellini.sagab.modules.audit.service.EventoSeguridadService;
import ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial;

import ec.edu.bellini.sagab.shared.exception.AuditedAccessDeniedException;
import ec.edu.bellini.sagab.modules.identity.entity.Rol;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.identity.repository.RolRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.springframework.data.domain.PageRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class SuperAdminService {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminService.class);
    private static final String ROL_SUPER_ADMIN = "SUPER_ADMIN";

    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final TokenCredencialService credenciales;
    private final EventoSeguridadService eventos;
    private final String modoEntregaCredencial;
    private final String webPublica;

    public SuperAdminService(UsuarioRepository usuarios, RolRepository roles,
                             TokenCredencialService credenciales,
                             EventoSeguridadService eventos,
                             @Value("${sagab.invitaciones.modo-envio:EMAIL}")
                             String modoEntregaCredencial,
                             @Value("${sagab.public-url:${SAGAB_PUBLIC_URL:http://localhost:8088}}")
                             String webPublica) {
        this.usuarios = usuarios;
        this.roles = roles;
        this.credenciales = credenciales;
        this.eventos = eventos;
        this.modoEntregaCredencial = normalizarModoEntrega(modoEntregaCredencial);
        this.webPublica = quitarBarraFinal(webPublica);
    }

    @Transactional(readOnly = true)
    public SuperAdminResponses.PaginaUsuarios listar(String q, String rol, String estado,
                                                 int pagina, int tamano, Authentication auth) {
        Usuario actor = usuarios.findByEmail(auth.getName())
                .orElseThrow(() -> new AccessDeniedException("La sesión no corresponde a una cuenta vigente"));
        var resultado = usuarios.buscarCuentas(
                limpiar(q), limpiar(rol).toUpperCase(), limpiar(estado).toUpperCase(),
                PageRequest.of(pagina, tamano));
        List<SuperAdminResponses.UsuarioCuenta> contenido = resultado.getContent().stream()
                .map(p -> respuesta(p, actor.getId()))
                .toList();
        return new SuperAdminResponses.PaginaUsuarios(
                contenido, resultado.getNumber(), resultado.getSize(),
                resultado.getTotalElements(), resultado.getTotalPages());
    }

    @Transactional
    public SuperAdminResponses.CredencialEmitidaResponse restablecerClave(
            Long idUsuario, Authentication auth, String ip, String userAgent) {
        bloquearGestionCuentas();
        Usuario actor = actorBloqueado(auth, ip, userAgent);
        if (actor.getId().equals(idUsuario)) {
            denegar(actor, "Intento de restablecer su propia contraseña", idUsuario, ip, userAgent);
        }

        Usuario objetivo = usuarios.findByIdForUpdate(idUsuario)
                .orElseThrow(() -> new NoSuchElementException("La cuenta seleccionada no existe"));
        if (tieneRol(objetivo, ROL_SUPER_ADMIN)) {
            denegar(actor, "Intento de restablecer otra cuenta SUPER_ADMIN",
                    objetivo.getId(), ip, userAgent);
        }
        boolean activacionPendiente = credenciales.tieneActivacionPendiente(objetivo);
        objetivo.setHashPassword(credenciales.generarHashNoUtilizable());
        objetivo.setDebeCambiarClave(true);
        objetivo.setIntentosFallidos((short) 0);
        objetivo.setBloqueadoHasta(null);
        if (objetivo.getEstado() == Usuario.EstadoUsuario.BLOQUEADO) {
            objetivo.setEstado(Usuario.EstadoUsuario.ACTIVO);
        }
        incrementarVersion(objetivo);
        usuarios.revocarRefreshTokens(objetivo.getId());
        usuarios.saveAndFlush(objetivo);
        TokenCredencialService.CredencialEmitida emitida;
        if (activacionPendiente) {
            emitida = credenciales.reenviarActivacion(objetivo, actor);
        } else {
            // Una cuenta deshabilitada intencionalmente puede definir una clave nueva, pero
            // RECUPERACION no cambia su estado; solo ACTIVACION habilita cuentas pendientes.
            emitida = credenciales.emitirRecuperacion(objetivo, actor);
        }
        eventos.cuentaGestionada(actor.getEmail(), "RESTABLECIMIENTO_CLAVE", objetivo.getId(),
                usernameSeguro(objetivo), ip, userAgent);
        return new SuperAdminResponses.CredencialEmitidaResponse(
                modoEntregaCredencial, enlaceAdministrativo(emitida));
    }

    @Transactional
    public void cambiarEstado(Long idUsuario, String nuevoEstado, Authentication auth,
                              String ip, String userAgent) {
        Usuario.EstadoUsuario estado = estadoGestionable(nuevoEstado);
        // Mutex global: dos SUPER_ADMIN no pueden deshabilitarse simultáneamente después de que
        // ambos hayan contado dos cuentas activas. Todas las operaciones toman primero este lock.
        bloquearGestionCuentas();
        Usuario actor = actorBloqueado(auth, ip, userAgent);
        if (estado == Usuario.EstadoUsuario.INACTIVO && actor.getId().equals(idUsuario)) {
            denegar(actor, "Intento de autodeshabilitación", idUsuario, ip, userAgent);
        }

        Usuario objetivo = usuarios.findByIdForUpdate(idUsuario)
                .orElseThrow(() -> new NoSuchElementException("La cuenta seleccionada no existe"));

        if (objetivo.getEstado() == estado
                && !(estado == Usuario.EstadoUsuario.ACTIVO
                     && objetivo.getBloqueadoHasta() != null)) {
            throw new IllegalArgumentException(estado == Usuario.EstadoUsuario.ACTIVO
                    ? "La cuenta ya está activa" : "La cuenta ya está inactiva");
        }

        if (estado == Usuario.EstadoUsuario.INACTIVO && tieneRol(objetivo, ROL_SUPER_ADMIN)) {
            denegar(actor, "Intento de deshabilitar otra cuenta SUPER_ADMIN",
                    objetivo.getId(), ip, userAgent);
        }

        objetivo.setEstado(estado);
        objetivo.setIntentosFallidos((short) 0);
        objetivo.setBloqueadoHasta(null);
        incrementarVersion(objetivo);
        usuarios.revocarRefreshTokens(objetivo.getId());
        if (estado == Usuario.EstadoUsuario.INACTIVO) {
            credenciales.revocarVigentes(objetivo);
        }
        usuarios.saveAndFlush(objetivo);

        String accion = estado == Usuario.EstadoUsuario.ACTIVO
                ? "CUENTA_HABILITADA" : "CUENTA_DESHABILITADA";
        eventos.cuentaGestionada(actor.getEmail(), accion, objetivo.getId(),
                usernameSeguro(objetivo), ip, userAgent);
    }

    @Transactional
    public void eliminarCuenta(Long idUsuario, Authentication auth, String ip, String userAgent) {
        bloquearGestionCuentas();
        Usuario actor = actorBloqueado(auth, ip, userAgent);
        if (actor.getId().equals(idUsuario)) {
            denegar(actor, "Intento de eliminar su propia cuenta", idUsuario, ip, userAgent);
        }

        Usuario objetivo = usuarios.findByIdForUpdate(idUsuario)
                .orElseThrow(() -> new NoSuchElementException("La cuenta seleccionada no existe"));
        if (objetivo.getEliminadaEn() != null) {
            throw new NoSuchElementException("La cuenta seleccionada no existe");
        }

        if (tieneRol(objetivo, ROL_SUPER_ADMIN)) {
            denegar(actor, "Intento de eliminar otra cuenta SUPER_ADMIN",
                    objetivo.getId(), ip, userAgent);
        }

        String usernameAnterior = usernameSeguro(objetivo);
        String sufijo = objetivo.getId() + "-" + UUID.randomUUID().toString().substring(0, 8);
        objetivo.setEmail("cuenta-eliminada-" + sufijo + "@invalid.local");
        objetivo.setUsername("eliminada-" + sufijo);
        objetivo.setHashPassword(credenciales.generarHashNoUtilizable());
        objetivo.setCedula(null);
        objetivo.setTelefono(null);
        objetivo.setEstado(Usuario.EstadoUsuario.INACTIVO);
        objetivo.setIntentosFallidos((short) 0);
        objetivo.setBloqueadoHasta(null);
        objetivo.setDebeCambiarClave(false);
        objetivo.setEliminadaEn(OffsetDateTime.now(ZoneOffset.UTC));
        if (objetivo.getRoles() == null) {
            objetivo.setRoles(new HashSet<>());
        } else {
            objetivo.getRoles().clear();
        }
        incrementarVersion(objetivo);
        usuarios.revocarRefreshTokens(objetivo.getId());
        credenciales.revocarVigentes(objetivo);
        usuarios.saveAndFlush(objetivo);

        eventos.cuentaGestionada(actor.getEmail(), "CUENTA_ELIMINADA", objetivo.getId(),
                usernameAnterior, ip, userAgent);
    }

    private Usuario actor(Authentication auth) {
        return usuarios.findByEmail(auth.getName())
                .orElseThrow(() -> new AccessDeniedException("La sesión no corresponde a una cuenta vigente"));
    }

    private Usuario actorBloqueado(Authentication auth, String ip, String userAgent) {
        Usuario actor = usuarios.findByEmailForUpdate(auth.getName())
                .orElseThrow(() -> new AccessDeniedException("La sesión no corresponde a una cuenta vigente"));
        if (actor.getEstado() != Usuario.EstadoUsuario.ACTIVO
                || !tieneRol(actor, ROL_SUPER_ADMIN)) {
            denegar(actor, "Cuenta ejecutora sin autorización vigente", actor.getId(), ip, userAgent);
        }
        return actor;
    }

    private void bloquearGestionCuentas() {
        roles.findByCodigoForUpdate(ROL_SUPER_ADMIN)
                .orElseThrow(() -> new IllegalStateException("Falta el rol SUPER_ADMIN en la base de datos"));
    }

    private SuperAdminResponses.UsuarioCuenta respuesta(
            UsuarioRepository.UsuarioCuentaProjection p, Long idActor) {
        List<String> rolesCuenta = p.getRoles() == null || p.getRoles().isBlank()
                ? List.of()
                : Arrays.stream(p.getRoles().split(",")).filter(s -> !s.isBlank()).toList();
        return new SuperAdminResponses.UsuarioCuenta(
                p.getIdUsuario(), p.getNombreCompleto(), p.getUsername(), p.getEmail(),
                rolesCuenta, p.getEstado(), p.getCedulaEnmascarada(),
                fecha(p.getUltimoAcceso()), fecha(p.getCreadoEn()),
                Boolean.TRUE.equals(p.getDebeCambiarClave()), p.getIdUsuario().equals(idActor));
    }

    private OffsetDateTime fecha(Instant valor) {
        return valor == null ? null : valor.atOffset(ZoneOffset.UTC);
    }

    private Usuario.EstadoUsuario estadoGestionable(String valor) {
        if ("ACTIVO".equals(valor)) return Usuario.EstadoUsuario.ACTIVO;
        if ("INACTIVO".equals(valor)) return Usuario.EstadoUsuario.INACTIVO;
        throw new IllegalArgumentException("El estado solo puede ser ACTIVO o INACTIVO");
    }

    private boolean tieneRol(Usuario usuario, String codigo) {
        return usuario.getRoles() != null
                && usuario.getRoles().stream().map(Rol::getCodigo).anyMatch(codigo::equals);
    }

    private void incrementarVersion(Usuario usuario) {
        usuario.setAuthVersion(Math.addExact(usuario.getAuthVersion(), 1));
    }

    private String limpiar(String valor) {
        return valor == null ? "" : valor.trim();
    }

    private String usernameSeguro(Usuario usuario) {
        return usuario.getUsername() == null ? "sin-username" : usuario.getUsername();
    }

    private String enlaceAdministrativo(TokenCredencialService.CredencialEmitida emitida) {
        if ("EMAIL".equals(modoEntregaCredencial) || emitida == null) return null;
        String ruta = emitida.tipo() == ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial.Tipo.ACTIVACION
                ? "activar-cuenta" : "restablecer-clave";
        return webPublica + "/#/" + ruta + "?token=" + emitida.token();
    }

    private String normalizarModoEntrega(String valor) {
        String modo = valor == null ? "" : valor.trim().toUpperCase(java.util.Locale.ROOT);
        if (!"EMAIL".equals(modo) && !"ADMIN_LINK".equals(modo) && !"BOTH".equals(modo)) {
            throw new IllegalArgumentException("El modo de entrega debe ser EMAIL, ADMIN_LINK o BOTH");
        }
        return modo;
    }

    private String quitarBarraFinal(String valor) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("Falta la URL pública de SAGAB");
        }
        String limpia = valor.trim();
        return limpia.endsWith("/") ? limpia.substring(0, limpia.length() - 1) : limpia;
    }

    private void denegar(Usuario actor, String motivo, Long idObjetivo,
                         String ip, String userAgent) {
        boolean auditado = true;
        try {
            eventos.accesoDenegado(actor.getEmail(), motivo + "; cuentaObjetivo=" + idObjetivo,
                    ip, userAgent);
        } catch (RuntimeException auditError) {
            auditado = false;
            log.warn("No se pudo registrar un rechazo de gestión de cuentas");
        }
        if (auditado) {
            throw new AuditedAccessDeniedException("No se permite esta operación de seguridad");
        }
        throw new AccessDeniedException("No se permite esta operación de seguridad");
    }
}
