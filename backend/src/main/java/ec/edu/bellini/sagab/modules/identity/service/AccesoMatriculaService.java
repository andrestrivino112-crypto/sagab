package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccesoMatriculaService {
    private final UsuarioRepository usuarios;
    private final TokenCredencialService credenciales;

    public AccesoMatriculaService(UsuarioRepository usuarios, TokenCredencialService credenciales) {
        this.usuarios = usuarios;
        this.credenciales = credenciales;
    }

    @Transactional
    public void actualizarTelefono(long id, String telefono) {
        var cuenta = usuarios.findByIdForUpdate(id).orElseThrow();
        if (cuenta.getEliminadaEn() == null && esCuentaEstudiantil(cuenta)) cuenta.setTelefono(telefono);
    }

    @Transactional
    public void retirar(long id) {
        var cuenta = usuarios.findByIdForUpdate(id).orElseThrow();
        if (cuenta.getEliminadaEn() != null) return;
        if (!esCuentaEstudiantil(cuenta)) {
            throw new IllegalArgumentException("Revise los roles de la cuenta asociada antes de retirar la matrícula");
        }
        cuenta.setEstado(Usuario.EstadoUsuario.INACTIVO);
        cuenta.setAuthVersion(Math.addExact(cuenta.getAuthVersion(), 1));
        usuarios.revocarRefreshTokens(id);
        credenciales.revocarVigentes(cuenta);
    }

    private boolean esCuentaEstudiantil(Usuario cuenta) {
        return cuenta.getRoles().size() == 1 && cuenta.getRoles().stream()
                .anyMatch(rol -> "ESTUDIANTE".equals(rol.getCodigo()));
    }
}
