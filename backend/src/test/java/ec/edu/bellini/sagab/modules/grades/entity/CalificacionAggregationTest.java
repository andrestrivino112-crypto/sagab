package ec.edu.bellini.sagab.modules.grades.entity;

import ec.edu.bellini.sagab.modules.academic.entity.AsignacionDocente;
import ec.edu.bellini.sagab.modules.academic.repository.AsignacionDocenteRepository;
import ec.edu.bellini.sagab.modules.academic.service.AsignacionDocenteService;
import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import ec.edu.bellini.sagab.modules.activities.entity.Tarea;
import ec.edu.bellini.sagab.modules.activities.repository.EntregaTareaRepository;
import ec.edu.bellini.sagab.modules.activities.repository.TareaRepository;
import ec.edu.bellini.sagab.modules.grades.repository.CalificacionRepository;
import ec.edu.bellini.sagab.modules.grades.repository.SolicitudCambioNotaRepository;
import ec.edu.bellini.sagab.modules.grades.service.CalificacionService;
import ec.edu.bellini.sagab.modules.grades.service.PapeletaPdfService;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import ec.edu.bellini.sagab.modules.notifications.service.NotificacionService;
import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.students.service.EstudianteService;
import ec.edu.bellini.sagab.modules.teachers.repository.DocenteRepository;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CalificacionAggregationTest {
    @Test
    void bloqueaAlumnoYVuelcaEntregaAntesDeLeerElPromedio() {
        EstudianteRepository estudiantes = mock(EstudianteRepository.class);
        EntregaTareaRepository entregas = mock(EntregaTareaRepository.class);
        CalificacionRepository calificaciones = mock(CalificacionRepository.class);
        Estudiante alumno = mock(Estudiante.class);
        AsignacionDocente asignacion = mock(AsignacionDocente.class);
        Tarea tarea = mock(Tarea.class);
        EntregaTarea entrega = mock(EntregaTarea.class);
        when(alumno.getId()).thenReturn(8L);
        when(asignacion.getId()).thenReturn(12L);
        when(tarea.getAsignacion()).thenReturn(asignacion);
        when(tarea.getParcial()).thenReturn((short) 1);
        when(entrega.getEstudiante()).thenReturn(alumno);
        when(entrega.getTarea()).thenReturn(tarea);
        when(estudiantes.findByIdForUpdate(8L)).thenReturn(Optional.of(alumno));
        when(entregas.promedioRevisado(8L, 12L, (short) 1)).thenReturn(new BigDecimal("8.25"));
        when(calificaciones.findByEstudianteIdAndIdAsignacionAndParcial(8L, 12L, (short) 1))
                .thenReturn(Optional.empty());
        when(calificaciones.save(any())).thenAnswer(i -> i.getArgument(0));
        CalificacionService service = new CalificacionService(calificaciones, estudiantes,
                mock(UsuarioRepository.class), mock(AsignacionDocenteRepository.class),
                mock(DocenteRepository.class), mock(EstudianteService.class), mock(NotificacionService.class),
                mock(AsignacionDocenteService.class), mock(PapeletaPdfService.class), mock(TareaRepository.class),
                entregas, mock(SolicitudCambioNotaRepository.class));

        Calificacion resultado = service.sincronizarDesdeActividades(entrega, 1L).orElseThrow();

        InOrder orden = inOrder(estudiantes, entregas, calificaciones);
        orden.verify(estudiantes).findByIdForUpdate(8L);
        orden.verify(entregas).flush();
        orden.verify(entregas).promedioRevisado(8L, 12L, (short) 1);
        assertEquals(new BigDecimal("8.25"), resultado.getPromedio());
        assertEquals(resultado.getPromedio(), resultado.getNotaTarea());
        assertEquals(resultado.getPromedio(), resultado.getNotaClase());
        assertEquals(resultado.getPromedio(), resultado.getNotaExamen());
        assertEquals("ACTIVIDADES", resultado.getOrigen());
    }
}
