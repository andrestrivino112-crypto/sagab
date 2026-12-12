package ec.edu.bellini.sagab.modules.audit.service;

import ec.edu.bellini.sagab.modules.audit.repository.AuditoriaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class AuditoriaService {
    private final AuditoriaRepository repository;
    public AuditoriaService(AuditoriaRepository repository) { this.repository = repository; }
    public List<Map<String, Object>> cambios(String tabla, String usuario, int pagina, int tamano) {
        validarPagina(pagina, tamano);
        return repository.cambios(tabla, usuario, pagina, tamano);
    }
    public List<Map<String, Object>> eventos(int pagina, int tamano) {
        validarPagina(pagina, tamano);
        return repository.eventos(pagina, tamano);
    }
    public List<Map<String, Object>> historialFila(String tabla, String idFila) {
        return repository.historialFila(tabla, idFila);
    }
    private void validarPagina(int pagina, int tamano) {
        if (pagina < 0 || pagina > 100000 || tamano < 1 || tamano > 200) {
            throw new IllegalArgumentException("Paginación inválida");
        }
    }
}
