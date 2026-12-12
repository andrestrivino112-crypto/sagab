package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.academic.service.AsignacionDocenteService;

import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.academic.entity.Paralelo;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.academic.repository.PeriodoAcademicoRepository;
import ec.edu.bellini.sagab.modules.students.repository.RepresentanteRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EstudianteServiceAuthorizationTest {

    @Test
    void docenteSoloPuedeAccederAEstudianteDeUnParaleloQueRealmenteDicta() {
        EstudianteRepository estudiantes = mock(EstudianteRepository.class);
        AsignacionDocenteService asignaciones = mock(AsignacionDocenteService.class);
        EstudianteService service = new EstudianteService(estudiantes,
                mock(RepresentanteRepository.class), mock(UsuarioRepository.class), asignaciones,
                mock(PeriodoAcademicoRepository.class));
        Estudiante estudiante = new Estudiante();
        Paralelo paralelo = new Paralelo();
        ReflectionTestUtils.setField(paralelo, "id", 7);
        estudiante.setParalelo(paralelo);
        when(estudiantes.findById(10L)).thenReturn(Optional.of(estudiante));
        var docente = new UsernamePasswordAuthenticationToken("docente@example.com", null,
                List.of(new SimpleGrantedAuthority("ROLE_DOCENTE")));

        when(asignaciones.esDocenteDelParalelo(7, "docente@example.com")).thenReturn(false, true);

        assertFalse(service.esPropio(10L, docente));
        assertTrue(service.esPropio(10L, docente));
        verify(asignaciones, org.mockito.Mockito.times(2))
                .esDocenteDelParalelo(7, "docente@example.com");
    }

    @Test
    void administracionMantieneAccesoGlobalSinConsultarLaFicha() {
        EstudianteRepository estudiantes = mock(EstudianteRepository.class);
        EstudianteService service = new EstudianteService(estudiantes,
                mock(RepresentanteRepository.class), mock(UsuarioRepository.class),
                mock(AsignacionDocenteService.class), mock(PeriodoAcademicoRepository.class));
        var admin = new UsernamePasswordAuthenticationToken("admin@example.com", null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        assertTrue(service.esPropio(999L, admin));
    }
}
