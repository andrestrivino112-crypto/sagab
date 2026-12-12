package ec.edu.bellini.sagab.modules.evaluations.controller;

import ec.edu.bellini.sagab.modules.evaluations.service.EvaluationService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.InternalResourceView;

@Controller
@RequestMapping("/api/evaluaciones")
@PreAuthorize("hasAnyRole('DOCENTE','SUPER_ADMIN')")
public class EvaluationPaperController {
    private final EvaluationService evaluaciones;
    private final String institucion;

    public EvaluationPaperController(EvaluationService evaluaciones,
            @Value("${sagab.institucion.nombre}") String institucion) {
        this.evaluaciones = evaluaciones;
        this.institucion = institucion;
    }

    @GetMapping(value = "/plantilla.html", produces = "text/html")
    public ModelAndView enBlanco(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return new ModelAndView(new InternalResourceView("/WEB-INF/impresion/evaluacion.jsp"))
                .addObject("institucion", institucion);
    }

    @GetMapping(value = "/{id}/plantilla.html", produces = "text/html")
    public ModelAndView evaluacion(@PathVariable long id, Authentication auth, HttpServletResponse response) {
        return enBlanco(response).addObject("hoja", evaluaciones.hoja(id, auth));
    }
}
