package ec.edu.bellini.sagab.modules.teachers.service;

import ec.edu.bellini.sagab.modules.teachers.dto.request.PersonalRequests;

import ec.edu.bellini.sagab.modules.identity.service.TokenCredencialService;

import ec.edu.bellini.sagab.modules.identity.entity.Rol;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.teachers.repository.DocenteRepository;
import ec.edu.bellini.sagab.modules.identity.repository.RolRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PersonalServiceSecurityTest {

    @Test
    void creaCuentaInactivaConHashAleatorioYEnviaActivacionAlCorreoPersonal() {
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        RolRepository roles = mock(RolRepository.class);
        DocenteRepository docentes = mock(DocenteRepository.class);
        TokenCredencialService credenciales = mock(TokenCredencialService.class);
        PersonalService service = new PersonalService(usuarios, roles, docentes, credenciales);
        Rol admin = new Rol();
        ReflectionTestUtils.setField(admin, "id", (short) 2);
        ReflectionTestUtils.setField(admin, "codigo", "ADMIN");
        ReflectionTestUtils.setField(admin, "nombre", "Administrador");
        when(roles.findByCodigo("ADMIN")).thenReturn(Optional.of(admin));
        when(credenciales.generarHashNoUtilizable()).thenReturn("hash-sin-clave-conocida");
        when(usuarios.saveAndFlush(any(Usuario.class))).thenAnswer(invocacion -> {
            Usuario usuario = invocacion.getArgument(0);
            usuario.setId(44L);
            return usuario;
        });

        service.crear(new PersonalRequests.CrearPersonalRequest(
                "Andrea María", "Pérez López", "1710034065",
                "Andrea.Personal@Example.com", "0991234567", "ADMIN", null));

        var captor = org.mockito.ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios).saveAndFlush(captor.capture());
        Usuario creada = captor.getValue();
        assertEquals("hash-sin-clave-conocida", creada.getHashPassword());
        assertEquals(Usuario.EstadoUsuario.INACTIVO, creada.getEstado());
        assertTrue(creada.isDebeCambiarClave());
        verify(credenciales).emitirActivacion(creada, "andrea.personal@example.com", null);
    }
}
