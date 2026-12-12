package ec.edu.bellini.sagab.modules.virtualclassrooms.controller;

import ec.edu.bellini.sagab.modules.virtualclassrooms.dto.request.AulaVirtualRequests;
import ec.edu.bellini.sagab.modules.virtualclassrooms.dto.response.AulaVirtualResponses;

import ec.edu.bellini.sagab.modules.virtualclassrooms.service.AulaVirtualService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/aulas-virtuales")
public class AulaVirtualController {
    private final AulaVirtualService servicio;
    public AulaVirtualController(AulaVirtualService servicio) { this.servicio = servicio; }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE','ESTUDIANTE','REPRESENTANTE')")
    public List<AulaVirtualResponses.ClaseResponse> listar(
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required=false) Long idAsignacion, @RequestParam(required=false) Long idEstudiante,
            Authentication auth) { return servicio.listar(desde,hasta,idAsignacion,idEstudiante,auth); }

    @GetMapping("/proveedor")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE','ESTUDIANTE','REPRESENTANTE')")
    public AulaVirtualResponses.ProveedorResponse proveedor() { return servicio.proveedor(); }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE','ESTUDIANTE','REPRESENTANTE')")
    public AulaVirtualResponses.ClaseResponse consultar(@PathVariable Long id, Authentication auth) {
        return servicio.consultar(id,auth);
    }
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE')")
    public AulaVirtualResponses.ClaseResponse crear(@Valid @RequestBody AulaVirtualRequests.GuardarClaseRequest req,
                                              Authentication auth) { return servicio.crear(req,auth); }
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE')")
    public AulaVirtualResponses.ClaseResponse editar(@PathVariable Long id,
            @Valid @RequestBody AulaVirtualRequests.GuardarClaseRequest req, Authentication auth) {
        return servicio.editar(id,req,auth);
    }
    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE')")
    public AulaVirtualResponses.ClaseResponse cancelar(@PathVariable Long id,
            @Valid @RequestBody AulaVirtualRequests.VersionRequest req, Authentication auth) {
        return servicio.cancelar(id,req.version(),auth);
    }
    @PatchMapping("/{id}/actividad")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE')")
    public AulaVirtualResponses.ClaseResponse actividad(@PathVariable Long id,
            @Valid @RequestBody AulaVirtualRequests.ActividadRequest req, Authentication auth) {
        return servicio.actividad(id,req.actividadPosterior(),auth);
    }
    @PostMapping("/{id}/recordatorios/reintentar")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE')")
    public void reintentar(@PathVariable Long id,Authentication auth) { servicio.reintentarRecordatorios(id,auth); }
    @PostMapping("/{id}/acceso")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE','ESTUDIANTE')")
    public ResponseEntity<AulaVirtualResponses.AccesoResponse> acceso(@PathVariable Long id,Authentication auth) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(servicio.acceso(id,auth));
    }
}
