package ec.edu.bellini.sagab.modules.audit.controller;

import ec.edu.bellini.sagab.modules.audit.service.AuditoriaService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/**
 * Panel de consulta para el rol AUDITOR (y ADMIN).
 * Solo lectura — la bitácora es inmutable a nivel de base de datos.
 */
@RestController
@RequestMapping("/api/auditoria")
@PreAuthorize("hasAnyRole('AUDITOR','ADMIN','SUPER_ADMIN')")
@Validated
public class AuditoriaController {

    private final AuditoriaService service;

    public AuditoriaController(AuditoriaService service) { this.service = service; }

    /** Historial de cambios de datos, con filtros opcionales y paginación. */
    @GetMapping("/cambios")
    public List<Map<String, Object>> cambios(
            @RequestParam(required = false) @Size(max = 80) String tabla,
            @RequestParam(required = false) @Size(max = 150) String usuario,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int pagina,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int tamano) {
        return service.cambios(tabla, usuario, pagina, tamano);
    }

    /** Eventos de seguridad: logins, fallos, exportaciones. */
    @GetMapping("/eventos")
    public List<Map<String, Object>> eventos(
            @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int pagina,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int tamano) {
        return service.eventos(pagina, tamano);
    }

    /** Trazabilidad completa de una fila específica (p.ej. una calificación). */
    @GetMapping("/historial/{tabla}/{idFila}")
    public List<Map<String, Object>> historialFila(
            @PathVariable @Size(min = 1, max = 80) String tabla,
            @PathVariable @Size(min = 1, max = 120) String idFila) {
        return service.historialFila(tabla, idFila);
    }
}
