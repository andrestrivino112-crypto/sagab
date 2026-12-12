package ec.edu.bellini.sagab.modules.students.controller;

import ec.edu.bellini.sagab.modules.students.dto.response.EstudianteResponses;


import ec.edu.bellini.sagab.modules.students.service.EstudianteService;
import ec.edu.bellini.sagab.modules.students.service.MatriculaPdfService;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpHeaders;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/estudiantes")
@Validated
public class EstudianteController {

    private final EstudianteService service;
    private final MatriculaPdfService matriculaPdfService;

    public EstudianteController(EstudianteService service, MatriculaPdfService matriculaPdfService) {
        this.service = service;
        this.matriculaPdfService = matriculaPdfService;
    }

    /** DOCENTE solo ve la nómina de un paralelo donde dicta; ADMIN y DECE (monitoreo de ausentismo) cualquiera. */
    @GetMapping("/paralelo/{idParalelo}")
    @PreAuthorize("hasAnyRole('DOCENTE','ADMIN','SUPER_ADMIN','DECE')")
    public List<EstudianteResponses.EstudianteResumen> porParalelo(@PathVariable Integer idParalelo, Authentication auth) {
        return service.porParalelo(idParalelo, auth);
    }

    /** Estudiantes a los que el usuario tiene acceso propio (representados, o el propio estudiante) — Portal Familiar. */
    @GetMapping("/mios")
    @PreAuthorize("hasAnyRole('REPRESENTANTE','ESTUDIANTE')")
    public List<EstudianteResponses.EstudianteConParalelo> mios(Authentication auth) {
        return service.mios(auth);
    }

    /**
     * Búsqueda por nombre o cédula (propia o del representante) — selector de estudiante en
     * Financiero (ADMIN) y en la búsqueda avanzada de Calificaciones (también DOCENTE: el
     * resultado solo trae nombre/código/paralelo, sin datos sensibles; la consulta de notas
     * en sí sigue restringida a las asignaciones propias del docente en CalificacionService).
     */
    @GetMapping("/buscar")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','DOCENTE')")
    public List<EstudianteResponses.EstudianteConParalelo> buscar(
            @RequestParam @NotBlank @Size(max = 120) String q) {
        return service.buscar(q);
    }

    @GetMapping("/matriculados")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public List<EstudianteResponses.EstudianteMatriculado> matriculados() {
        return service.matriculadosPeriodoActivo();
    }

    @GetMapping("/{idEstudiante}/matricula.pdf")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public ResponseEntity<byte[]> fichaMatricula(@PathVariable Long idEstudiante) {
        byte[] pdf = matriculaPdfService.generar(idEstudiante);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"ficha-matricula-" + idEstudiante + ".pdf\"")
                .body(pdf);
    }
}
