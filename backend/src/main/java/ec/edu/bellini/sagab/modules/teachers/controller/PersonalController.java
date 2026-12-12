package ec.edu.bellini.sagab.modules.teachers.controller;

import ec.edu.bellini.sagab.modules.teachers.dto.request.PersonalRequests;
import ec.edu.bellini.sagab.modules.teachers.dto.response.PersonalResponses;


import ec.edu.bellini.sagab.modules.teachers.service.PersonalService;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Alta y listado de cuentas de Secretaría y Docente — exclusivo de ADMIN/SUPER_ADMIN. */
@RestController
@RequestMapping("/api/personal")
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
public class PersonalController {

    private final PersonalService service;

    public PersonalController(PersonalService service) { this.service = service; }

    @PostMapping
    public PersonalResponses.PersonalResponse crear(@Valid @RequestBody PersonalRequests.CrearPersonalRequest req) {
        return service.crear(req);
    }

    @GetMapping
    public List<PersonalResponses.PersonalResumen> listar() {
        return service.listar();
    }
}
