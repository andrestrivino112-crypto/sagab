package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.academic.entity.Paralelo;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MatriculaPdfServiceTest {

    @Test
    void generaFichaPdfConDatosDirectosSinCuentaFamiliar() {
        EstudianteRepository repositorio = mock(EstudianteRepository.class);
        MatriculaPdfService service = new MatriculaPdfService(repositorio, "Institución de prueba");
        Estudiante estudiante = estudianteCompleto();
        when(repositorio.findById(7L)).thenReturn(Optional.of(estudiante));

        byte[] pdf = service.generar(7L);

        assertTrue(pdf.length > 1_000);
        assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
    }

    @Test
    void rechazaEstudianteInexistente() {
        EstudianteRepository repositorio = mock(EstudianteRepository.class);
        when(repositorio.findById(99L)).thenReturn(Optional.empty());
        MatriculaPdfService service = new MatriculaPdfService(repositorio, "Institución de prueba");

        assertThrows(java.util.NoSuchElementException.class, () -> service.generar(99L));
    }

    private Estudiante estudianteCompleto() {
        Paralelo paralelo = new Paralelo();
        ReflectionTestUtils.setField(paralelo, "id", 3);
        ReflectionTestUtils.setField(paralelo, "nivel", "1° BGU");
        ReflectionTestUtils.setField(paralelo, "seccion", "A");
        ReflectionTestUtils.setField(paralelo, "anioLectivo", "2025-2026");

        Estudiante estudiante = new Estudiante();
        estudiante.setId(7L);
        estudiante.setCodigo("EST-0007");
        estudiante.setCedula("1710034065");
        estudiante.setNombres("Ana María");
        estudiante.setApellidos("Pérez López");
        estudiante.setFechaNacimiento(LocalDate.of(2010, 5, 12));
        estudiante.setGenero("F");
        estudiante.setTelefono("0991234567");
        estudiante.setParalelo(paralelo);
        estudiante.setTipoSangre("O+");
        estudiante.setCondicionMedica("Ninguna");
        estudiante.setInstitucionProcedencia("Escuela anterior");
        estudiante.setContactoEmergencia("María 0991112233");
        estudiante.setRepresentanteNombres("Carlos");
        estudiante.setRepresentanteApellidos("Pérez");
        estudiante.setRepresentanteCedula("1718013723");
        estudiante.setParentesco("Padre");
        estudiante.setRepresentanteEmail("carlos@example.com");
        estudiante.setRepresentanteTelefono("0987654321");
        estudiante.setDireccion("Calle Principal 123");
        estudiante.setDocumentosEntregados("cedula_est,partida,foto,conducta");
        estudiante.setActivo(true);
        ReflectionTestUtils.setField(estudiante, "creadoEn", OffsetDateTime.parse("2026-08-14T10:00:00-05:00"));
        return estudiante;
    }
}
