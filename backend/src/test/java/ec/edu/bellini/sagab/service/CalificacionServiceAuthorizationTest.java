package ec.edu.bellini.sagab.service;

import ec.edu.bellini.sagab.repository.AsignacionDocenteRepository;
import ec.edu.bellini.sagab.repository.CalificacionRepository;
import ec.edu.bellini.sagab.repository.DocenteRepository;
import ec.edu.bellini.sagab.repository.EntregaTareaRepository;
import ec.edu.bellini.sagab.repository.EstudianteRepository;
import ec.edu.bellini.sagab.repository.SolicitudCambioNotaRepository;
import ec.edu.bellini.sagab.repository.TareaRepository;
import ec.edu.bellini.sagab.repository.UsuarioRepository;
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
