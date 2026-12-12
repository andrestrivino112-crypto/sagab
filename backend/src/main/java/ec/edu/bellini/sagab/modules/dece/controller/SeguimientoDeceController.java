package ec.edu.bellini.sagab.modules.dece.controller;

import ec.edu.bellini.sagab.modules.dece.dto.request.SeguimientoDeceRequests;
import ec.edu.bellini.sagab.modules.dece.dto.response.SeguimientoDeceResponses;

import ec.edu.bellini.sagab.modules.dece.entity.SeguimientoDece;
import ec.edu.bellini.sagab.modules.dece.service.SeguimientoDeceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/dece/seguimientos")
@PreAuthorize("hasRole('DECE')")
@Validated
public class SeguimientoDeceController {

    private final SeguimientoDeceService service;

    public SeguimientoDeceController(SeguimientoDeceService service) {
        this.service = service;
    }

    @GetMapping("/estudiantes")
    public List<SeguimientoDeceResponses.BusquedaEstudianteResponse> buscarEstudiantes(
            @RequestParam @Size(min = 2, max = 120) String q) {
        return service.buscarEstudiantes(q);
    }

    @GetMapping
    public List<SeguimientoDeceResponses.SeguimientoResponse> listar(
            @RequestParam(required = false) @Size(max = 120) String q,
            @RequestParam(required = false) SeguimientoDece.EstadoSeguimiento estado) {
        return service.listar(q, estado);
    }

    @GetMapping("/{id}")
    public SeguimientoDeceResponses.SeguimientoResponse detalle(@PathVariable Long id) {
        return service.detalle(id);
    }

    @PostMapping
    public SeguimientoDeceResponses.SeguimientoResponse crear(
            @Valid @RequestBody SeguimientoDeceRequests.CrearRequest req, Authentication auth) {
        return service.crear(req, auth);
    }

    @PutMapping("/{id}")
    public SeguimientoDeceResponses.SeguimientoResponse editar(@PathVariable Long id,
            @Valid @RequestBody SeguimientoDeceRequests.EditarRequest req, Authentication auth) {
        return service.editar(id, req, auth);
    }

    @DeleteMapping("/{id}")
    public void eliminar(@PathVariable Long id, Authentication auth) {
        service.eliminar(id, auth);
    }

    @GetMapping("/{id}/historial")
    public List<SeguimientoDeceResponses.HistorialResponse> historial(@PathVariable Long id) {
        return service.historial(id);
    }

    @PostMapping("/{id}/mensajes")
    public SeguimientoDeceResponses.MensajeHistorialResponse enviarMensaje(@PathVariable Long id,
            @Valid @RequestBody SeguimientoDeceRequests.EnviarMensajeRequest req, Authentication auth) {
        return service.enviarMensaje(id, req, auth);
    }

    @GetMapping("/{id}/mensajes")
    public List<SeguimientoDeceResponses.MensajeHistorialResponse> historialMensajes(@PathVariable Long id) {
        return service.historialMensajes(id);
    }
}
