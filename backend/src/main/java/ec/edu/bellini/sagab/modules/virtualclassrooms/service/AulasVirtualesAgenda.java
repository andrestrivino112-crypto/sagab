package ec.edu.bellini.sagab.modules.virtualclassrooms.service;

import ec.edu.bellini.sagab.modules.calendar.dto.response.CalendarioResponses;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.util.List;

/** Contrato público consumido por calendario; no expone repositorios internos del módulo. */
@Service
public class AulasVirtualesAgenda {
    private final AulaVirtualService aulas;
    public AulasVirtualesAgenda(AulaVirtualService aulas) { this.aulas = aulas; }
    public List<CalendarioResponses.CalendarioItemResponse> listar(LocalDate desde, LocalDate hasta, Authentication auth) {
        boolean permitido = auth.getAuthorities().stream().anyMatch(a -> List.of("ROLE_ADMIN","ROLE_SUPER_ADMIN",
                "ROLE_DOCENTE","ROLE_ESTUDIANTE","ROLE_REPRESENTANTE").contains(a.getAuthority()));
        if (!permitido) return List.of();
        return aulas.listar(desde,hasta,null,null,auth).stream().map(c -> new CalendarioResponses.CalendarioItemResponse(
                "clase-virtual-"+c.idClase(),null,"CLASE_VIRTUAL",c.titulo(),c.descripcion(),c.inicio(),c.fin(),
                "SAGAB Aulas Virtuales","ACADEMICO","#1565C0",("CANCELADA".equals(c.estado())?"CANCELADO":"PROGRAMADA".equals(c.estado())?"PROGRAMADO":"PUBLICADO"),null,c.docente(),null,c.materia(),
                c.docente(),c.idClase(),"/aulas-virtuales?clase="+c.idClase(),List.of())).toList();
    }
}
