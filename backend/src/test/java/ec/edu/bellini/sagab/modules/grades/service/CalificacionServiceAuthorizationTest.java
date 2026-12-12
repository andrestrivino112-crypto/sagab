package ec.edu.bellini.sagab.modules.grades.service;

import ec.edu.bellini.sagab.modules.academic.service.AsignacionDocenteService;
import ec.edu.bellini.sagab.modules.notifications.service.NotificacionService;
import ec.edu.bellini.sagab.modules.students.service.EstudianteService;

import ec.edu.bellini.sagab.modules.academic.repository.AsignacionDocenteRepository;
import ec.edu.bellini.sagab.modules.grades.repository.CalificacionRepository;
import ec.edu.bellini.sagab.modules.teachers.repository.DocenteRepository;
import ec.edu.bellini.sagab.modules.activities.repository.EntregaTareaRepository;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.grades.repository.SolicitudCambioNotaRepository;
import ec.edu.bellini.sagab.modules.activities.repository.TareaRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CalificacionServiceAuthorizationTest {

    @Test
    void papeletaNoSeGeneraSiElEstudianteNoPerteneceAlSolicitante() {
        EstudianteService estudiantes = mock(EstudianteService.class);
        PapeletaPdfService pdf = mock(PapeletaPdfService.class);
        Authentication auth = mock(Authentication.class);
        when(estudiantes.esPropio(22L, auth)).thenReturn(false);
        CalificacionService service = new CalificacionService(
                mock(CalificacionRepository.class), mock(EstudianteRepository.class),
                mock(UsuarioRepository.class), mock(AsignacionDocenteRepository.class),
                mock(DocenteRepository.class), estudiantes, mock(NotificacionService.class),
                mock(AsignacionDocenteService.class), pdf, mock(TareaRepository.class),
                mock(EntregaTareaRepository.class), mock(SolicitudCambioNotaRepository.class));

        assertThrows(AccessDeniedException.class,
                () -> service.generarPapeleta(22L, 3, auth));

        verifyNoInteractions(pdf);
    }
}
