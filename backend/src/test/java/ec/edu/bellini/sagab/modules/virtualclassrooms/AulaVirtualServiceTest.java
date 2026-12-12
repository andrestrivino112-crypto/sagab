package ec.edu.bellini.sagab.modules.virtualclassrooms;

import ec.edu.bellini.sagab.modules.virtualclassrooms.dto.request.AulaVirtualRequests;

import ec.edu.bellini.sagab.modules.academic.entity.AsignacionDocente;
import ec.edu.bellini.sagab.modules.academic.entity.Materia;
import ec.edu.bellini.sagab.modules.academic.repository.AsignacionDocenteRepository;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.students.repository.RepresentanteRepository;
import ec.edu.bellini.sagab.modules.teachers.entity.Docente;

import ec.edu.bellini.sagab.modules.virtualclassrooms.entity.ClaseVirtual;
import ec.edu.bellini.sagab.modules.virtualclassrooms.repository.ClaseVirtualRepository;
import ec.edu.bellini.sagab.modules.virtualclassrooms.service.*;
import ec.edu.bellini.sagab.modules.academic.service.AsignacionDocenteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import ec.edu.bellini.sagab.modules.virtualclassrooms.repository.AulaVirtualOperationsRepository;
import ec.edu.bellini.sagab.modules.academic.service.AcademicAccessService;
import ec.edu.bellini.sagab.modules.identity.service.IdentityDirectory;
import ec.edu.bellini.sagab.modules.students.service.StudentDirectory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AulaVirtualServiceTest {
    @Mock ClaseVirtualRepository clases;
    @Mock AsignacionDocenteRepository asignaciones;
    @Mock AsignacionDocenteService permisos;
    @Mock UsuarioRepository usuarios;
    @Mock EstudianteRepository estudiantes;
    @Mock RepresentanteRepository representantes;
    @Mock VideoconferenciaProvider video;
    @Mock AulaVirtualRecordatorioService recordatorios;
    @Mock AulaVirtualOperationsRepository operaciones;
    @Mock(answer=Answers.RETURNS_DEEP_STUBS) AsignacionDocente asignacion;
    AulaVirtualService servicio;
    ClaseVirtual clase;

    @BeforeEach void preparar() {
        servicio = new AulaVirtualService(clases, new AcademicAccessService(asignaciones, permisos,
                new IdentityDirectory(usuarios), new StudentDirectory(estudiantes, representantes)),
                video,recordatorios,operaciones);
        clase = new ClaseVirtual(); clase.setId(5L); clase.setAsignacion(asignacion); clase.setTitulo("Clase de práctica");
        clase.setSala("sagab-abc"); clase.setInicio(OffsetDateTime.now().minusMinutes(1));
        clase.setFin(OffsetDateTime.now().plusMinutes(30));
        lenient().when(asignacion.getId()).thenReturn(8L);
        lenient().when(asignacion.getParalelo().getId()).thenReturn(3);
        lenient().when(asignacion.getDocente().getUsuario().getEmail()).thenReturn("docente@test.invalid");
        lenient().when(asignacion.getDocente().getUsuario().nombreCompleto()).thenReturn("Docente");
        lenient().when(asignacion.getMateria().getNombre()).thenReturn("Materia");
        lenient().when(asignacion.getParalelo().etiqueta()).thenReturn("Curso A");
    }
    private Authentication auth(String email,String rol) {
        Usuario usuario = mock(Usuario.class);
        when(usuarios.findByEmail(email)).thenReturn(Optional.of(usuario));
        lenient().when(usuario.getId()).thenReturn(10L);
        lenient().when(usuario.nombreCompleto()).thenReturn("Participante");
        return new UsernamePasswordAuthenticationToken(email,"",List.of(new SimpleGrantedAuthority("ROLE_"+rol)));
    }
    private Authentication estudiante(int paralelo) {
        Authentication auth = auth("estudiante@test.invalid","ESTUDIANTE");
        Estudiante estudiante = mock(Estudiante.class,Answers.RETURNS_DEEP_STUBS);
        when(estudiantes.findByUsuarioId(10L)).thenReturn(Optional.of(estudiante));
        when(estudiante.isActivo()).thenReturn(true); when(estudiante.getParalelo().getId()).thenReturn(paralelo);
        return auth;
    }

    @Test void estudianteDeOtroCursoNoPuedeConsultarClase() {
        Authentication auth = estudiante(99); when(clases.findById(5L)).thenReturn(Optional.of(clase));
        assertThrows(AccessDeniedException.class,()->servicio.consultar(5L,auth));
        verifyNoInteractions(video,operaciones);
    }
    @Test void docenteAjenoNoPuedeObtenerCredencial() {
        Authentication auth = auth("otro@test.invalid","DOCENTE");
        when(clases.bloquear(5L)).thenReturn(Optional.of(clase));
        assertThrows(AccessDeniedException.class,()->servicio.acceso(5L,auth));
        verifyNoInteractions(video,operaciones);
    }
    @Test void claseCanceladaNoEmiteTokenNiEvidencia() {
        Authentication auth = estudiante(3); clase.setEstado("CANCELADA");
        when(clases.bloquear(5L)).thenReturn(Optional.of(clase));
        assertThrows(IllegalArgumentException.class,()->servicio.acceso(5L,auth)); verifyNoInteractions(video,operaciones);
    }
    @Test void claseFueraDeVentanaNoEmiteToken() {
        Authentication auth = estudiante(3); clase.setInicio(OffsetDateTime.now().plusHours(1));
        when(clases.bloquear(5L)).thenReturn(Optional.of(clase));
        assertThrows(IllegalArgumentException.class,()->servicio.acceso(5L,auth)); verifyNoInteractions(video,operaciones);
    }
    @Test void estudianteObtienePermisoParticipanteYTokenLimitadoPorFin() {
        Authentication auth = estudiante(3); clase.setFin(OffsetDateTime.now().plusSeconds(40));
        when(clases.bloquear(5L)).thenReturn(Optional.of(clase));
        servicio.acceso(5L,auth);
        ArgumentCaptor<Instant> expira = ArgumentCaptor.forClass(Instant.class);
        verify(video).emitirAcceso(eq("sagab-abc"),eq(10L),eq("Participante"),eq(false),any(),expira.capture());
        assertEquals(clase.getFin().toInstant(),expira.getValue());
        verify(operaciones).registrarIngreso(5L,10L);
    }
    @Test void proveedorDeshabilitadoNoRegistraFalsaConexion() {
        Authentication auth = estudiante(3); when(clases.bloquear(5L)).thenReturn(Optional.of(clase));
        when(video.emitirAcceso(anyString(),anyLong(),anyString(),anyBoolean(),any(),any()))
                .thenThrow(new IllegalArgumentException("Proveedor sin configurar"));
        assertThrows(IllegalArgumentException.class,()->servicio.acceso(5L,auth)); verifyNoInteractions(operaciones);
    }
    @Test void versionObsoletaImpideSobrescribirReprogramacion() {
        Authentication auth = new UsernamePasswordAuthenticationToken("docente@test.invalid","",
                List.of(new SimpleGrantedAuthority("ROLE_DOCENTE")));
        when(clases.bloquear(5L)).thenReturn(Optional.of(clase)); clase.setVersion(3);
        var req = new AulaVirtualRequests.GuardarClaseRequest(8L,"Título",null,
                OffsetDateTime.now().plusHours(1),OffsetDateTime.now().plusHours(2),2L);
        assertThrows(IllegalArgumentException.class,()->servicio.editar(5L,req,auth));
        verify(permisos).exigirDueñoDeAsignacion(asignacion,auth); verifyNoInteractions(recordatorios);
    }
    @Test void cancelacionRepetidaEsIdempotente() {
        Authentication auth = new UsernamePasswordAuthenticationToken("docente@test.invalid","",
                List.of(new SimpleGrantedAuthority("ROLE_DOCENTE")));
        when(clases.bloquear(5L)).thenReturn(Optional.of(clase));
        servicio.cancelar(5L,0L,auth); servicio.cancelar(5L,0L,auth);
        assertEquals("CANCELADA",clase.getEstado()); verify(recordatorios,times(1)).cancelar(5L);
    }
    @Test void fechaInvalidaNoPersisteClases() {
        Authentication auth = new UsernamePasswordAuthenticationToken("docente@test.invalid","",
                List.of(new SimpleGrantedAuthority("ROLE_DOCENTE")));
        when(asignaciones.findById(8L)).thenReturn(Optional.of(asignacion));
        when(asignacion.getPeriodo().isActivo()).thenReturn(true);
        var req = new AulaVirtualRequests.GuardarClaseRequest(8L,"Título",null,
                OffsetDateTime.now().plusHours(1),OffsetDateTime.now().plusHours(10),null);
        assertThrows(IllegalArgumentException.class,()->servicio.crear(req,auth)); verify(clases,never()).saveAndFlush(any());
    }
}
