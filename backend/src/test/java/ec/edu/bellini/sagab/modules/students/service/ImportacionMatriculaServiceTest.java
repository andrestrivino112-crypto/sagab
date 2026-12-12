package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses.MatriculaResponse;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ImportacionMatriculaServiceTest {
    private static final String CABECERA = String.join(",", MatriculaCsvParser.CABECERA);

    private final AltaMatriculas matriculas = mock(AltaMatriculas.class);
    private final ImportacionMatriculaService service = new ImportacionMatriculaService(
            new MatriculaCsvParser(), matriculas, Validation.buildDefaultValidatorFactory().getValidator());

    private static String fila(String cedula) {
        return "Alumno Uno,Ficticio Prueba," + cedula + ",2011-01-15,M,1° BGU,A,2026-2027,,Calle Ficticia 1,,,,"
                + "Representante Demo,Ficticio Prueba,1700001017,Madre,representante@example.com,0990000001,"
                + "Contacto Demo 0990000001,cedula_est|partida|foto|conducta";
    }

    private static MockMultipartFile csv(String contenido) {
        return new MockMultipartFile("archivo", "matriculas.csv", "text/csv", contenido.getBytes(StandardCharsets.UTF_8));
    }

    private static MatriculaResponse creada() {
        return new MatriculaResponse(1L, "EST-0001", "usuario.demo", "EMAIL", null);
    }

    @Test
    void matriculaCadaFilaYConvierteOpcionalesVaciosEnNull() {
        when(matriculas.crear(any(), any())).thenAnswer(i -> {
            MatriculaRequest r = i.getArgument(0);
            assertNull(r.telefonoEstudiante());
            assertNull(r.tipoSangre());
            assertEquals(4, r.documentos().size());
            return creada();
        });
        var resultado = service.importar(csv(CABECERA + "\r\n" + fila("1700000019") + "\r\n" + fila("1700000027") + "\r\n"));
        assertEquals(2, resultado.total());
    }

    @Test
    void aceptaPuntoYComaBomYLineasVaciasDeHojaDeCalculo() {
        when(matriculas.crear(any(), any())).thenReturn(creada());
        String contenido = "﻿" + (CABECERA + "\n" + fila("1700000019") + "\n").replace(',', ';') + ";;;;\n";
        assertEquals(1, service.importar(csv(contenido)).total());
    }

    @Test
    void unaFilaInvalidaImpideMatricularYNoRepiteElValorRecibido() {
        var error = assertThrows(IllegalArgumentException.class,
                () -> service.importar(csv(CABECERA + "\n" + fila("1700000019") + "\n" + fila("12AB") + "\n")));
        assertTrue(error.getMessage().contains("Fila 3: estudianteCedula"));
        assertFalse(error.getMessage().contains("12AB"));
        verifyNoInteractions(matriculas);
    }

    @Test
    void rechazaCedulaRepetidaDentroDelArchivo() {
        var error = assertThrows(IllegalArgumentException.class,
                () -> service.importar(csv(CABECERA + "\n" + fila("1700000019") + "\n" + fila("1700000019") + "\n")));
        assertTrue(error.getMessage().contains("repetida"));
        verifyNoInteractions(matriculas);
    }

    @Test
    void propagaElRechazoDeNegocioConElNumeroDeFilaParaRevertirTodo() {
        when(matriculas.crear(any(), any())).thenReturn(creada())
                .thenThrow(new IllegalArgumentException("El paralelo seleccionado no existe"));
        var error = assertThrows(IllegalArgumentException.class,
                () -> service.importar(csv(CABECERA + "\n" + fila("1700000019") + "\n" + fila("1700000027") + "\n")));
        assertTrue(error.getMessage().startsWith("Fila 3: El paralelo"));
    }

    @Test
    void rechazaCabeceraDistintaExcesoDeFilasYExtensionNoCsv() {
        assertThrows(IllegalArgumentException.class, () -> service.importar(csv("a,b\n1,2\n")));
        assertThrows(IllegalArgumentException.class,
                () -> service.importar(csv(CABECERA + "\n" + (fila("1700000019") + "\n").repeat(101))));
        assertThrows(IllegalArgumentException.class, () -> service.importar(
                new MockMultipartFile("archivo", "a.xlsx", "application/octet-stream", new byte[] {1})));
        verifyNoInteractions(matriculas);
    }
}
