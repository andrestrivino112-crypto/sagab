package ec.edu.bellini.sagab.modules.students.controller;

import ec.edu.bellini.sagab.modules.students.dto.request.ActualizarMatriculaRequest;
import ec.edu.bellini.sagab.modules.students.dto.request.ConsultaMatriculasRequest;
import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import ec.edu.bellini.sagab.modules.students.dto.response.EstudianteResponses.EstudianteMatriculado;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses.ImportacionResponse;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses.MatriculaResponse;
import ec.edu.bellini.sagab.shared.dto.response.PaginaResponse;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResumenResponse;
import ec.edu.bellini.sagab.modules.students.service.GestionMatriculaService;
import ec.edu.bellini.sagab.modules.students.service.ImportacionMatriculaService;
import ec.edu.bellini.sagab.modules.students.service.MatriculaService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;

@RestController
@RequestMapping("/api/matriculas")
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
@Validated
public class MatriculaController {
    private final MatriculaService altas;
    private final GestionMatriculaService gestion;

    private final ImportacionMatriculaService importaciones;

    public MatriculaController(MatriculaService altas, GestionMatriculaService gestion,
                               ImportacionMatriculaService importaciones) {
        this.importaciones = importaciones;
        this.altas = altas;
        this.gestion = gestion;
    }

    @PostMapping
    public ResponseEntity<MatriculaResponse> crear(@Valid @RequestBody MatriculaRequest req) {
        var creada = altas.crear(req);
        return ResponseEntity.created(URI.create("/api/matriculas/" + creada.idEstudiante()))
                .cacheControl(CacheControl.noStore()).header("Pragma", "no-cache").body(creada);
    }

    /** Matrícula masiva; la respuesta puede incluir enlaces de activación, por eso no se almacena. */
    @PostMapping(value = "/importaciones", consumes = "multipart/form-data")
    public ResponseEntity<ImportacionResponse> importar(@RequestParam("archivo") MultipartFile archivo) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore()).header("Pragma", "no-cache")
                .body(importaciones.importar(archivo));
    }

    @GetMapping
    public PaginaResponse<MatriculaResumenResponse> listar(@Valid @ModelAttribute ConsultaMatriculasRequest consulta) {
        return gestion.listar(consulta);
    }

    @GetMapping("/{id}")
    public EstudianteMatriculado obtener(@PathVariable @Positive long id) {
        return gestion.ficha(id);
    }

    @PutMapping("/{id}")
    public EstudianteMatriculado actualizar(@PathVariable @Positive long id,
                                            @Valid @RequestBody ActualizarMatriculaRequest datos) {
        return gestion.actualizar(id, datos);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirar(@PathVariable @Positive long id) {
        gestion.retirar(id);
    }
}
