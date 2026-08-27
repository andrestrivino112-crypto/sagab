package ec.edu.bellini.sagab.controller;

import ec.edu.bellini.sagab.dto.CalificacionDtos;
import ec.edu.bellini.sagab.service.SolicitudCambioNotaService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@RestController
@RequestMapping("/api/calificaciones/solicitudes")
@Validated
public class SolicitudCambioNotaController {
    private final SolicitudCambioNotaService service;

    public SolicitudCambioNotaController(SolicitudCambioNotaService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasRole('DOCENTE')")
    public CalificacionDtos.SolicitudCambioResponse crear(
            @Valid @RequestBody CalificacionDtos.CrearSolicitudCambioRequest req,
            Authentication auth) {
        return service.solicitar(req, auth);
    }

    @GetMapping("/mias")
    @PreAuthorize("hasRole('DOCENTE')")
    public List<CalificacionDtos.SolicitudCambioResponse> mias(Authentication auth) {
        return service.mias(auth);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public List<CalificacionDtos.SolicitudCambioResponse> listar(
            @RequestParam(required = false) @Size(max = 20) String estado) {
        return service.listarSecretaria(estado);
    }

    @PostMapping("/{id}/resolver")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public CalificacionDtos.SolicitudCambioResponse resolver(
            @PathVariable Long id,
            @Valid @RequestBody CalificacionDtos.ResolverSolicitudCambioRequest req,
            Authentication auth) {
        return service.resolver(id, req, auth);
    }
}
