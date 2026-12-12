package ec.edu.bellini.sagab.modules.calendar.controller;

import ec.edu.bellini.sagab.modules.calendar.dto.request.CalendarioRequests;
import ec.edu.bellini.sagab.modules.calendar.dto.response.CalendarioResponses;

import ec.edu.bellini.sagab.modules.calendar.service.CalendarioService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/calendario")
public class CalendarioController {
    private final CalendarioService service;

    public CalendarioController(CalendarioService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE','DECE','ESTUDIANTE','REPRESENTANTE','AUDITOR')")
    public List<CalendarioResponses.CalendarioItemResponse> listar(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            Authentication auth) {
        return service.listar(desde, hasta, auth);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public CalendarioResponses.CalendarioItemResponse crear(@Valid @RequestBody CalendarioRequests.GuardarEventoRequest req,
                                                        Authentication auth) {
        return service.crear(req, auth);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public CalendarioResponses.CalendarioItemResponse editar(@PathVariable Long id,
            @Valid @RequestBody CalendarioRequests.GuardarEventoRequest req) {
        return service.editar(id, req);
    }

    @PostMapping("/{id}/duplicar")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public CalendarioResponses.CalendarioItemResponse duplicar(@PathVariable Long id, Authentication auth) {
        return service.duplicar(id, auth);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public void eliminar(@PathVariable Long id) { service.eliminar(id); }

    @PostMapping(value = "/{id}/adjuntos", consumes = "multipart/form-data")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public CalendarioResponses.AdjuntoResponse subirAdjunto(@PathVariable Long id,
            @RequestParam(required = false) String nombre,
            @RequestParam("archivo") MultipartFile archivo, Authentication auth) {
        return service.subirAdjunto(id, nombre, archivo, auth);
    }

    @GetMapping("/adjuntos/{idAdjunto}/descarga")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE','DECE','ESTUDIANTE','REPRESENTANTE','AUDITOR')")
    public ResponseEntity<Map<String, String>> descargarAdjunto(@PathVariable Long idAdjunto,
                                                                 Authentication auth) {
        return ResponseEntity.ok(Map.of("url", service.urlDescargaAdjunto(idAdjunto, auth)));
    }

    @DeleteMapping("/adjuntos/{idAdjunto}")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public void eliminarAdjunto(@PathVariable Long idAdjunto) { service.eliminarAdjunto(idAdjunto); }
}
