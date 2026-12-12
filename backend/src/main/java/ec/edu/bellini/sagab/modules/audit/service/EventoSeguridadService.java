package ec.edu.bellini.sagab.modules.audit.service;

import ec.edu.bellini.sagab.modules.audit.repository.EventoSeguridadRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registra eventos de seguridad a nivel de aplicación
 * (login, login fallido, accesos denegados, exportaciones)
 * en la tabla inmutable auditoria.evento_seguridad.
 */
@Service
public class EventoSeguridadService {

    private final EventoSeguridadRepository repository;

    public EventoSeguridadService(EventoSeguridadRepository repository) { this.repository = repository; }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void loginExitoso(String email, String ip, String userAgent) {
        registrar("LOGIN", email, "Inicio de sesión exitoso", ip, userAgent);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void loginFallido(String email, String motivo, String ip, String userAgent) {
        registrar("LOGIN_FALLIDO", email, motivo, ip, userAgent);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logout(String email, String ip, String userAgent) {
        registrar("LOGOUT", email, "Cierre de sesión y revocación de credenciales",
                ip, userAgent);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void cuentaGestionada(String actor, String accion, Long idObjetivo, String usernameObjetivo,
                                 String ip, String userAgent) {
        registrar(accion, actor,
                accion + "; cuentaObjetivo=" + idObjetivo + "; username=" + usernameObjetivo,
                ip, userAgent);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void accesoDenegado(String actor, String motivo, String ip, String userAgent) {
        registrar("ACCESO_DENEGADO", actor, motivo, ip, userAgent);
    }

    private void registrar(String operacion, String usuario, String detalle, String ip, String userAgent) {
        repository.insertar(operacion, usuario, detalle, normalizarIp(ip), limitar(userAgent, 300));
    }

    private String normalizarIp(String ip) {
        return ip == null || ip.isBlank() ? null : ip;
    }

    private String limitar(String valor, int maximo) {
        if (valor == null) return null;
        return valor.length() <= maximo ? valor : valor.substring(0, maximo);
    }
}
