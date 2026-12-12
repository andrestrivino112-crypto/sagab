package ec.edu.bellini.sagab.modules.activities.service;

import ec.edu.bellini.sagab.modules.activities.dto.request.TareaRequests;

import ec.edu.bellini.sagab.modules.academic.service.AsignacionDocenteService;
import ec.edu.bellini.sagab.modules.grades.service.CalificacionService;
import ec.edu.bellini.sagab.modules.notifications.service.NotificacionService;
import ec.edu.bellini.sagab.modules.storage.service.FileValidationService;
import ec.edu.bellini.sagab.modules.storage.service.StorageService;
import ec.edu.bellini.sagab.modules.students.service.EstudianteService;

import ec.edu.bellini.sagab.modules.evaluations.service.EvaluationActivityGuard;
import ec.edu.bellini.sagab.modules.academic.entity.AsignacionDocente;
import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.academic.entity.Materia;
import ec.edu.bellini.sagab.modules.academic.entity.Paralelo;
import ec.edu.bellini.sagab.modules.activities.entity.Tarea;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.academic.repository.AsignacionDocenteRepository;
import ec.edu.bellini.sagab.modules.activities.repository.EntregaTareaRepository;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.activities.repository.TareaAdjuntoRepository;
import ec.edu.bellini.sagab.modules.activities.repository.TareaRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

class TareaServiceTest {

    @Test
    void evaluacionNoAdmiteEntregaMedianteLaRutaLegacyDeArchivos() {
        Fixture f = new Fixture();
        when(f.estudianteService.esPropio(12L, f.auth)).thenReturn(true);
        doThrow(new IllegalArgumentException("Esta actividad se gestiona desde Evaluaciones"))
                .when(f.evaluaciones).exigirActividadTradicional(33L);

        assertThrows(IllegalArgumentException.class,
                () -> f.service.subirEntrega(33L, 12L, mock(MultipartFile.class), f.auth));

        verifyNoInteractions(f.entregas, f.storage, f.validacion);
    }

    @Test
    void crearRechazaFechaNoFuturaYPuntajesIncompatiblesConLaColumna() {
        Fixture f = new Fixture();

        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> f.service.crear(crear(OffsetDateTime.now().minusMinutes(1), new BigDecimal("10.00")), f.auth)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> f.service.crear(crear(OffsetDateTime.now().plusDays(1), null), f.auth)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> f.service.crear(crear(OffsetDateTime.now().plusDays(1), new BigDecimal("1000.00")), f.auth)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> f.service.crear(crear(OffsetDateTime.now().plusDays(1), new BigDecimal("1.001")), f.auth)));

        verifyNoInteractions(f.asignaciones, f.tareas, f.usuarios, f.estudiantes, f.entregas);
    }

    @Test
    void editarTambienRechazaFechaVencidaAntesDeBuscarLaTarea() {
        Fixture f = new Fixture();
        var req = new TareaRequests.EditarTareaRequest(
                "Título", null, OffsetDateTime.now().minusSeconds(1), (short) 1, new BigDecimal("10.00"));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> f.service.editar(3L, req, f.auth));

        assertTrue(error.getMessage().contains("futuro"));
        verifyNoInteractions(f.tareas);
    }

    @Test
    void crearConDatosValidosConservaPuntajeYGeneraLaRespuesta() {
        Fixture f = new Fixture();
        AsignacionDocente asignacion = asignacion(5L, 7, "Matemáticas");
        Usuario usuario = new Usuario();
        usuario.setId(9L);
        when(f.asignaciones.findById(5L)).thenReturn(Optional.of(asignacion));
        when(f.usuarios.findByEmail("docente@example.com")).thenReturn(Optional.of(usuario));
        when(f.tareas.save(any(Tarea.class))).thenAnswer(invocacion -> {
            Tarea tarea = invocacion.getArgument(0);
            tarea.setId(20L);
            return tarea;
        });
        when(f.estudiantes.findByParaleloIdAndActivoTrueOrderByApellidosAscNombresAsc(7)).thenReturn(List.of());

        var resultado = f.service.crear(
                crear(OffsetDateTime.now().plusDays(2), new BigDecimal("12.50")), f.auth);

        assertEquals(20L, resultado.idTarea());
        assertEquals(new BigDecimal("12.50"), resultado.puntaje());
        assertEquals("Matemáticas", resultado.materia());
    }

    @Test
    void entregaYaEnviadaNoPermiteReemplazarArchivoAunqueLaFechaSigaAbierta() {
        Fixture f = new Fixture();
        Estudiante estudiante = new Estudiante();
        estudiante.setId(12L);
        Tarea tarea = new Tarea();
        tarea.setId(33L);
        tarea.setFechaLimite(OffsetDateTime.now().plusDays(2));
        EntregaTarea entrega = new EntregaTarea();
        entrega.setTarea(tarea);
        entrega.setEstudiante(estudiante);
        entrega.setEstado(EntregaTarea.EstadoEntrega.ENTREGADO);
        entrega.setArchivoUrl("deberes/33/12/original.pdf");
        entrega.setFechaEntrega(OffsetDateTime.now().minusMinutes(5));
        MultipartFile reemplazo = mock(MultipartFile.class);

        when(f.estudianteService.esPropio(12L, f.auth)).thenReturn(true);
        when(f.entregas.findByTareaIdAndEstudianteIdForUpdate(33L, 12L))
                .thenReturn(Optional.of(entrega));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> f.service.subirEntrega(33L, 12L, reemplazo, f.auth));

        assertTrue(error.getMessage().contains("ya fue enviado"));
        verifyNoInteractions(f.validacion, f.storage);
    }

    @Test
    void noPermiteMoverDeParcialUnaTareaConEntregasIniciadas() {
        Fixture f = new Fixture();
        Tarea tarea = new Tarea();
        tarea.setId(33L);
        tarea.setParcial((short) 1);
        EntregaTarea entrega = new EntregaTarea();
        entrega.setEstado(EntregaTarea.EstadoEntrega.ENTREGADO);
        when(f.tareas.findById(33L)).thenReturn(Optional.of(tarea));
        when(f.entregas.findByTareaId(33L)).thenReturn(List.of(entrega));
        var req = new TareaRequests.EditarTareaRequest(
                "Título", null, OffsetDateTime.now().plusDays(1), (short) 2,
                new BigDecimal("10.00"));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> f.service.editar(33L, req, f.auth));

        assertTrue(error.getMessage().contains("cambiar el parcial"));
        verify(f.tareas, never()).save(any());
    }

    @Test
    void revisarTomaLockPesimistaAntesDeEvaluarElEstado() {
        Fixture f = new Fixture();
        EntregaTarea pendiente = new EntregaTarea();
        pendiente.setEstado(EntregaTarea.EstadoEntrega.PENDIENTE);
        Tarea tarea = new Tarea();
        pendiente.setTarea(tarea);
        when(f.entregas.findByIdForUpdate(44L)).thenReturn(Optional.of(pendiente));

        assertThrows(IllegalArgumentException.class,
                () -> f.service.revisar(44L, new TareaRequests.RevisarEntregaRequest(null, null), f.auth));

        verify(f.entregas).findByIdForUpdate(44L);
        verify(f.entregas, never()).findById(44L);
    }

    private static TareaRequests.CrearTareaRequest crear(OffsetDateTime limite, BigDecimal puntaje) {
        return new TareaRequests.CrearTareaRequest(5L, "Título", "Descripción", limite, (short) 1, puntaje);
    }

    private static AsignacionDocente asignacion(Long id, Integer idParalelo, String materiaNombre) {
        Paralelo paralelo = new Paralelo();
        ReflectionTestUtils.setField(paralelo, "id", idParalelo);
        ReflectionTestUtils.setField(paralelo, "nivel", "1° BGU");
        ReflectionTestUtils.setField(paralelo, "seccion", "A");
        Materia materia = new Materia();
        ReflectionTestUtils.setField(materia, "nombre", materiaNombre);
        AsignacionDocente asignacion = new AsignacionDocente();
        asignacion.setId(id);
        asignacion.setParalelo(paralelo);
        asignacion.setMateria(materia);
        return asignacion;
    }

    private static class Fixture {
        final TareaRepository tareas = mock(TareaRepository.class);
        final EntregaTareaRepository entregas = mock(EntregaTareaRepository.class);
        final TareaAdjuntoRepository adjuntos = mock(TareaAdjuntoRepository.class);
        final AsignacionDocenteRepository asignaciones = mock(AsignacionDocenteRepository.class);
        final EstudianteRepository estudiantes = mock(EstudianteRepository.class);
        final UsuarioRepository usuarios = mock(UsuarioRepository.class);
        final EstudianteService estudianteService = mock(EstudianteService.class);
        final AsignacionDocenteService asignacionService = mock(AsignacionDocenteService.class);
        final StorageService storage = mock(StorageService.class);
        final FileValidationService validacion = mock(FileValidationService.class);
        final CalificacionService calificacionService = mock(CalificacionService.class);
        final NotificacionService notificacionService = mock(NotificacionService.class);
        final EvaluationActivityGuard evaluaciones = mock(EvaluationActivityGuard.class);
        final Authentication auth = mock(Authentication.class);
        final TareaService service = new TareaService(tareas, entregas, adjuntos, asignaciones,
                estudiantes, usuarios, estudianteService, asignacionService, storage, validacion,
                calificacionService, notificacionService, evaluaciones, 20);

        Fixture() {
            when(auth.getName()).thenReturn("docente@example.com");
        }
    }
}
