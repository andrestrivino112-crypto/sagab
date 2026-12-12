package ec.edu.bellini.sagab.modules.academic.controller;

import ec.edu.bellini.sagab.modules.academic.dto.response.ParaleloResponses;

import ec.edu.bellini.sagab.modules.academic.service.ParaleloService;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/paralelos")
public class ParaleloController {

    private final ParaleloService service;

    public ParaleloController(ParaleloService service) { this.service = service; }

    /** ADMIN administra matrícula; DECE y AUDITOR requieren la lista para reportes institucionales. */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DECE','AUDITOR')")
    public List<ParaleloResponses.ParaleloResponse> listar() {
        return service.delAnioLectivoVigente();
    }
}
