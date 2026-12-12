package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Contrato público de consulta de identidad para otros módulos. */
@Service
@Transactional(readOnly = true)
public class IdentityDirectory {
    private final UsuarioRepository usuarios;
    public IdentityDirectory(UsuarioRepository usuarios) { this.usuarios = usuarios; }
    public Usuario actual(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) throw new AccessDeniedException("Acceso denegado");
        return usuarios.findByEmail(auth.getName()).orElseThrow(() -> new AccessDeniedException("Acceso denegado"));
    }
}
