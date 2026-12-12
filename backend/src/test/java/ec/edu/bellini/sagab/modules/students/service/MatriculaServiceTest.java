package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses;

import ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial;
import ec.edu.bellini.sagab.modules.identity.service.TokenCredencialService;

import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.academic.entity.Paralelo;
import ec.edu.bellini.sagab.modules.identity.entity.Rol;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.activities.repository.EntregaTareaRepository;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.academic.repository.ParaleloRepository;
import ec.edu.bellini.sagab.modules.identity.repository.RolRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MatriculaServiceTest {

    @Test
    void creaSoloCuentaEstudianteYGuardaDatosFamiliaresEnLaFicha() {
        var estudiantes = mock(EstudianteRepository.class);
        var usuarios = mock(UsuarioRepository.class);
        var roles = mock(RolRepository.class);
        var paralelos = mock(ParaleloRepository.class);
        var entregas = mock(EntregaTareaRepository.class);
        var credenciales = mock(TokenCredencialService.class);
        var service = new MatriculaService(estudiantes, usuarios, roles, paralelos, entregas,
                credenciales, "estudiantes.ejemplo.edu.ec", "ADMIN_LINK",
                "https://sagab.example.com");

        Paralelo paralelo = new Paralelo();
        ReflectionTestUtils.setField(paralelo, "id", 13);
        ReflectionTestUtils.setField(paralelo, "nivel", "2° BGU");
        ReflectionTestUtils.setField(paralelo, "seccion", "A");
        ReflectionTestUtils.setField(paralelo, "anioLectivo", "2025-2026");
        Rol rolEstudiante = rol((short) 6, "ESTUDIANTE");

        when(paralelos.findByNivelAndSeccionAndAnioLectivo("2° BGU", "A", "2025-2026"))
                .thenReturn(Optional.of(paralelo));
        when(roles.findByCodigo("ESTUDIANTE")).thenReturn(Optional.of(rolEstudiante));
        when(usuarios.findByUsername(any())).thenReturn(Optional.empty());
        when(credenciales.generarHashNoUtilizable()).thenReturn("hash-seguro-aleatorio");
        when(credenciales.emitirActivacionMatricula(any(Usuario.class), any(String.class),
                any(String.class), org.mockito.ArgumentMatchers.isNull())).thenReturn(
                new TokenCredencialService.CredencialEmitida(
                        ec.edu.bellini.sagab.modules.identity.entity.TokenCredencial.Tipo.ACTIVACION,
                        "token-seguro-sin-datos-personales"));
        when(usuarios.saveAndFlush(any(Usuario.class))).thenAnswer(invocacion -> {
            Usuario usuario = invocacion.getArgument(0);
            usuario.setId(102L);
            return usuario;
        });
        when(estudiantes.siguienteCodigoSecuencial()).thenReturn(7L);
        when(estudiantes.saveAndFlush(any(Estudiante.class))).thenAnswer(invocacion -> {
            Estudiante estudiante = invocacion.getArgument(0);
            estudiante.setId(301L);
            return estudiante;
        });

        MatriculaResponses.MatriculaResponse resultado = service.crear(solicitudCompleta(), ec.edu.bellini.sagab.modules.students.entity.OrigenMatricula.SAGAB);

        ArgumentCaptor<Estudiante> estudianteCaptor = ArgumentCaptor.forClass(Estudiante.class);
        verify(estudiantes).saveAndFlush(estudianteCaptor.capture());
        Estudiante guardado = estudianteCaptor.getValue();
        ArgumentCaptor<Usuario> usuarioCaptor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios, times(1)).saveAndFlush(usuarioCaptor.capture());
        Usuario cuentaEstudiante = usuarioCaptor.getValue();

        assertAll(
                () -> assertEquals(301L, resultado.idEstudiante()),
                () -> assertEquals("EST-0007", resultado.codigo()),
                () -> assertEquals(cuentaEstudiante.getUsername(), resultado.usuarioEstudiante()),
                () -> assertEquals("ADMIN_LINK", resultado.canalActivacion()),
                () -> assertEquals(
                        "https://sagab.example.com/#/activar-cuenta?token=token-seguro-sin-datos-personales",
                        resultado.enlaceActivacion()),
                () -> assertFalse(resultado.enlaceActivacion().contains("1710034065")),
                () -> assertSame(paralelo, guardado.getParalelo()),
                () -> assertSame(cuentaEstudiante, guardado.getUsuario()),
                () -> assertNull(guardado.getRepresentante()),
                () -> assertEquals("Carlos", guardado.getRepresentanteNombres()),
                () -> assertEquals("Pérez", guardado.getRepresentanteApellidos()),
                () -> assertEquals("1718013723", guardado.getRepresentanteCedula()),
                () -> assertEquals("Padre", guardado.getParentesco()),
                () -> assertEquals("representante.e2e@example.com", guardado.getRepresentanteEmail()),
                () -> assertEquals("0987654321", guardado.getRepresentanteTelefono()),
                () -> assertEquals("Calle Principal 123", guardado.getDireccion()),
                () -> assertEquals("cedula_est,partida,foto,conducta", guardado.getDocumentosEntregados()),
                () -> assertTrue(cuentaEstudiante.getRoles().contains(rolEstudiante)),
                () -> assertTrue(cuentaEstudiante.isDebeCambiarClave()),
                () -> assertEquals(Usuario.EstadoUsuario.INACTIVO, cuentaEstudiante.getEstado()),
                () -> assertEquals("hash-seguro-aleatorio", cuentaEstudiante.getHashPassword()),
                () -> assertTrue(cuentaEstudiante.getEmail().endsWith("@estudiantes.ejemplo.edu.ec")),
                () -> assertTrue(guardado.isActivo()));
        verify(paralelos).findByNivelAndSeccionAndAnioLectivo("2° BGU", "A", "2025-2026");
        verify(entregas).crearPendientesParaTareasAbiertas(
                org.mockito.ArgumentMatchers.eq(301L), org.mockito.ArgumentMatchers.eq(13),
                any(java.time.OffsetDateTime.class));
        verify(credenciales).emitirActivacionMatricula(
                cuentaEstudiante, "representante.e2e@example.com", "EST-0007", null);
    }

    @Test
    void rechazaDocumentosFaltantesDuplicadosODesconocidosAntesDeCrearDatos() {
        var estudiantes = mock(EstudianteRepository.class);
        var usuarios = mock(UsuarioRepository.class);
        var roles = mock(RolRepository.class);
        var paralelos = mock(ParaleloRepository.class);
        var entregas = mock(EntregaTareaRepository.class);
        var credenciales = mock(TokenCredencialService.class);
        var service = new MatriculaService(estudiantes, usuarios, roles, paralelos, entregas,
                credenciales, "estudiantes.ejemplo.edu.ec", "ADMIN_LINK",
                "https://sagab.example.com");

        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> service.crear(solicitud(List.of("cedula_est", "partida", "foto")), ec.edu.bellini.sagab.modules.students.entity.OrigenMatricula.SAGAB)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> service.crear(solicitud(List.of("cedula_est", "partida", "foto", "foto")), ec.edu.bellini.sagab.modules.students.entity.OrigenMatricula.SAGAB)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> service.crear(solicitud(List.of("cedula_est", "partida", "foto", "otro")), ec.edu.bellini.sagab.modules.students.entity.OrigenMatricula.SAGAB)));

        verifyNoInteractions(estudiantes, usuarios, roles, paralelos, entregas, credenciales);
    }

    private MatriculaRequests.MatriculaRequest solicitud(List<String> documentos) {
        return new MatriculaRequests.MatriculaRequest(
                "Ana María", "Pérez López", "1710034065", LocalDate.of(2010, 5, 12), "F",
                "1° BGU", "A", "2026-2027", null, "Calle Principal 123", "0991234567",
                "O+", null, "Carlos", "Pérez", "1718013723", "Padre",
                "carlos@example.com", "0987654321", "María 0991112233", documentos);
    }

    private MatriculaRequests.MatriculaRequest solicitudCompleta() {
        return new MatriculaRequests.MatriculaRequest(
                "Ana María", "Pérez López", "1710034065", LocalDate.of(2010, 5, 12), "F",
                "2° BGU", "A", "2025-2026", null, "Calle Principal 123", "0991234567",
                "O+", null, "Carlos", "Pérez", "1718013723", "Padre",
                "representante.e2e@example.com", "0987654321", "María 0991112233",
                List.of("cedula_est", "partida", "foto", "conducta"));
    }

    private Rol rol(short id, String codigo) {
        Rol rol = new Rol();
        ReflectionTestUtils.setField(rol, "id", id);
        ReflectionTestUtils.setField(rol, "codigo", codigo);
        ReflectionTestUtils.setField(rol, "nombre", codigo);
        return rol;
    }
}
