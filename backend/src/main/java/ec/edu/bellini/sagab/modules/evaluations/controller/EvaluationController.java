package ec.edu.bellini.sagab.modules.evaluations.controller;

import ec.edu.bellini.sagab.modules.evaluations.dto.request.ConsultaResultadosRequest;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.ResultadosPaginaResponse;
import ec.edu.bellini.sagab.modules.evaluations.service.EvaluationResultsService;
import ec.edu.bellini.sagab.modules.evaluations.dto.request.ConsultaEvaluacionesRequest;
import ec.edu.bellini.sagab.shared.dto.response.PaginaResponse;
import ec.edu.bellini.sagab.modules.evaluations.dto.request.EvaluationRequests.*;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.EvaluationResponses.*;
import ec.edu.bellini.sagab.modules.evaluations.service.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;

@RestController @RequestMapping("/api/evaluaciones") @Validated
public class EvaluationController {
    private final EvaluationService service;
    private final EvaluationFileService archivos;
    private final EvaluationResultsService consultas;
    private final EvaluationExportService reportes;
    private final EvaluationMaintenanceService maintenance;
    public EvaluationController(EvaluationService service,EvaluationFileService archivos,EvaluationExportService reportes,
            EvaluationMaintenanceService maintenance, EvaluationResultsService consultas) {
        this.consultas = consultas;
        this.service=service;this.archivos=archivos;this.reportes=reportes;this.maintenance=maintenance;
    }
    @GetMapping("/operacion") @PreAuthorize("hasRole('SUPER_ADMIN')")
    public List<Map<String,Object>> operacion(Authentication auth) { return maintenance.estados(auth); }
    @PostMapping("/operacion/{tipo}/{id}/reintentar") @PreAuthorize("hasRole('SUPER_ADMIN')")
    public void reintentar(@PathVariable @jakarta.validation.constraints.Pattern(regexp="INTENTO|PARTICIPANTE") String tipo,
            @PathVariable @jakarta.validation.constraints.Positive Long id,Authentication auth) {
        maintenance.reintentar(tipo,id,auth);
    }
    @PostMapping @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public Evaluacion crear(@Valid @RequestBody Guardar req,Authentication auth) { return service.crear(req,auth); }
    @GetMapping("/asignacion/{id}") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public List<Evaluacion> listar(@PathVariable Long id,Authentication auth) { return service.porAsignacion(id,auth); }
    @GetMapping("/asignacion/{id}/pagina")
    @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public PaginaResponse<Evaluacion> buscar(@PathVariable long id,
            @Valid @ModelAttribute ConsultaEvaluacionesRequest consulta, Authentication auth) {
        return service.buscar(id, consulta, auth);
    }
    @GetMapping("/{id}") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public Evaluacion obtener(@PathVariable Long id,Authentication auth) { return service.obtener(id,auth); }
    @PutMapping("/{id}") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public Evaluacion guardar(@PathVariable Long id,@Valid @RequestBody Guardar req,Authentication auth) { return service.guardar(id,req,auth); }
    @PostMapping("/{id}/publicar") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public Evaluacion publicar(@PathVariable Long id,Authentication auth) { return service.publicar(id,auth); }
    @PostMapping("/{id}/duplicar") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public Evaluacion duplicar(@PathVariable Long id,Authentication auth) { return service.duplicar(id,auth); }
    @GetMapping("/estudiante/{id}") @PreAuthorize("hasAnyRole('ESTUDIANTE','REPRESENTANTE','SUPER_ADMIN','DOCENTE')")
    public List<Resumen> estudiante(@PathVariable Long id,Authentication auth) { return service.paraEstudiante(id,auth); }
    @PostMapping("/{id}/intentos") @PreAuthorize("hasRole('ESTUDIANTE')")
    public Intento iniciar(@PathVariable Long id,@Valid @RequestBody Iniciar req,Authentication auth) { return service.iniciar(id,req,auth); }
    @GetMapping("/intentos/{id}") @PreAuthorize("hasRole('ESTUDIANTE')")
    public Intento recuperar(@PathVariable Long id,Authentication auth) { return service.recuperar(id,auth); }
    @PutMapping("/intentos/{id}/respuestas") @PreAuthorize("hasRole('ESTUDIANTE')")
    public Intento respuestas(@PathVariable Long id,@Valid @RequestBody Respuestas req,Authentication auth) { return service.guardarRespuestas(id,req,auth); }
    @PostMapping("/intentos/{id}/entregar") @PreAuthorize("hasRole('ESTUDIANTE')")
    public Intento entregar(@PathVariable Long id,Authentication auth) { return service.entregar(id,auth); }
    @PostMapping("/{id}/finalizar") @PreAuthorize("hasRole('ESTUDIANTE')")
    public void finalizar(@PathVariable Long id,Authentication auth) { service.finalizar(id,auth); }
    @GetMapping("/intentos/{id}/revision") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public Intento revision(@PathVariable Long id,Authentication auth) { return service.verRevision(id,auth); }
    @PostMapping("/intentos/{id}/revision") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public Intento revisar(@PathVariable Long id,@Valid @RequestBody Revisar req,Authentication auth) { return service.revisar(id,req,auth); }
    @PostMapping("/{id}/resultados/publicar") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public void publicarResultados(@PathVariable Long id,Authentication auth) { service.publicarResultados(id,auth); }
    @GetMapping("/{id}/resultados") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public Resultados resultados(@PathVariable Long id,Authentication auth) { return consultas.completos(id,auth); }
    @GetMapping("/{id}/resultados/pagina")
    @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public ResultadosPaginaResponse buscarResultados(@PathVariable long id,
            @Valid @ModelAttribute ConsultaResultadosRequest consulta, Authentication auth) {
        return consultas.buscar(id, consulta, auth);
    }
    @GetMapping("/{id}/resultados.csv") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public ResponseEntity<byte[]> csv(@PathVariable Long id,Authentication auth) {
        return descarga(reportes.csv(consultas.completos(id,auth)),"text/csv;charset=UTF-8","evaluacion.csv");
    }
    @GetMapping("/{id}/resultados.pdf") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id,Authentication auth) {
        return descarga(reportes.pdf(consultas.completos(id,auth)),"application/pdf","evaluacion.pdf");
    }
    private ResponseEntity<byte[]> descarga(byte[] bytes,String tipo,String nombre) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(tipo)).cacheControl(CacheControl.noStore())
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+nombre+"\"")
            .header("X-Content-Type-Options","nosniff").body(bytes);
    }
    @PostMapping(value="/{id}/imagenes",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public Archivo imagen(@PathVariable Long id,@RequestParam("archivo") MultipartFile archivo,Authentication auth) {
        return archivos.imagen(id,archivo,auth);
    }
    @PostMapping(value="/intentos/{id}/archivos",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ESTUDIANTE')")
    public Archivo archivo(@PathVariable Long id,@RequestParam @Size(max=64) String pregunta,
            @RequestParam("archivo") MultipartFile archivo,Authentication auth) { return archivos.respuesta(id,pregunta,archivo,auth); }
    @GetMapping("/{id}/plantilla/imagenes/{archivo}")
    @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
    public ResponseEntity<byte[]> imagenDeHoja(@PathVariable long id, @PathVariable long archivo, Authentication auth) {
        return descarga(archivos.imagenDeHoja(id, archivo, auth), "application/octet-stream", "imagen");
    }

    @GetMapping("/archivos/{id}/descarga") @PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN','ESTUDIANTE')")
    public Map<String,String> descargar(@PathVariable Long id,Authentication auth) { return Map.of("url",archivos.descarga(id,auth)); }
    @ExceptionHandler(EvaluationConflictException.class)
    public ResponseEntity<Map<String,String>> conflicto(EvaluationConflictException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("mensaje",e.getMessage()));
    }
}
