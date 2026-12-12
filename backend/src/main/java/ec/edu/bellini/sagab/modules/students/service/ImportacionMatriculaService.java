package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses.ImportacionResponse;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses.MatriculaResponse;
import ec.edu.bellini.sagab.modules.students.entity.OrigenMatricula;
import ec.edu.bellini.sagab.shared.exception.DuplicadoException;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Matrícula masiva (CSV por REST y XML por SOAP). Cada registro pasa por el mismo {@link MatriculaService#crear}
 * del alta individual. Es todo o nada: cualquier fila rechazada revierte el archivo
 * completo, y los correos de activación salen solo después del commit.
 * Los mensajes indican fila y campo, nunca repiten el valor recibido.
 */
@Service
public class ImportacionMatriculaService implements ImportacionMatriculas {
    private static final int MAX_ERRORES = 10;

    private final MatriculaCsvParser parser;
    private final AltaMatriculas matriculas;
    private final Validator validator;

    public ImportacionMatriculaService(MatriculaCsvParser parser, AltaMatriculas matriculas, Validator validator) {
        this.parser = parser;
        this.matriculas = matriculas;
        this.validator = validator;
    }

    @Override
    @Transactional
    public ImportacionResponse importar(MultipartFile archivo) {
        // La fila 1 del archivo es la cabecera.
        return matricular(parser.parse(leer(archivo)), "Fila", 2, OrigenMatricula.CSV);
    }

    @Override
    @Transactional
    public ImportacionResponse importar(List<MatriculaRequest> estudiantes) {
        if (estudiantes == null || estudiantes.isEmpty() || estudiantes.size() > MatriculaCsvParser.MAX_FILAS) {
            throw new IllegalArgumentException(
                    "Envíe entre 1 y " + MatriculaCsvParser.MAX_FILAS + " estudiantes.");
        }
        return matricular(estudiantes, "Estudiante", 1, OrigenMatricula.SOAP_EXTERNO);
    }

    private ImportacionResponse matricular(List<MatriculaRequest> filas, String etiqueta, int primero,
                                           OrigenMatricula origen) {
        validar(filas, etiqueta, primero);
        List<MatriculaResponse> creadas = new ArrayList<>();
        for (int i = 0; i < filas.size(); i++) {
            try {
                creadas.add(matriculas.crear(filas.get(i), origen));
            } catch (IllegalArgumentException e) {
                String mensaje = etiqueta + " " + (i + primero) + ": " + e.getMessage()
                        + ". No se guardó ninguna matrícula.";
                if (e instanceof DuplicadoException duplicado) {
                    throw new DuplicadoException(duplicado.campo(), mensaje);
                }
                throw new IllegalArgumentException(mensaje);
            }
        }
        return new ImportacionResponse(creadas.size(), List.copyOf(creadas));
    }

    private byte[] leer(MultipartFile archivo) {
        String nombre = archivo == null ? null : archivo.getOriginalFilename();
        if (nombre == null || !nombre.toLowerCase(Locale.ROOT).endsWith(".csv")
                || archivo.isEmpty() || archivo.getSize() > MatriculaCsvParser.MAX_BYTES) {
            throw new IllegalArgumentException("Adjunte un CSV de hasta 200 KB.");
        }
        try {
            return archivo.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo leer el CSV.");
        }
    }

    /** Revisa formato y cédulas repetidas de todo el archivo antes de escribir nada. */
    private void validar(List<MatriculaRequest> filas, String etiqueta, int primero) {
        List<String> errores = new ArrayList<>();
        Set<String> cedulas = new HashSet<>();
        for (int i = 0; i < filas.size(); i++) {
            String posicion = etiqueta + " " + (i + primero);
            validator.validate(filas.get(i)).stream()
                    .map(v -> v.getPropertyPath().toString())
                    .distinct().sorted()
                    .forEach(campo -> errores.add(posicion + ": " + campo + " no es válido"));
            if (!cedulas.add(filas.get(i).estudianteCedula())) {
                errores.add(posicion + ": estudianteCedula está repetida en el envío");
            }
        }
        if (!errores.isEmpty()) {
            String detalle = String.join("; ", errores.subList(0, Math.min(MAX_ERRORES, errores.size())));
            int restantes = errores.size() - MAX_ERRORES;
            throw new IllegalArgumentException(detalle + (restantes > 0 ? "; y " + restantes + " errores más" : "")
                    + ". No se guardó ninguna matrícula.");
        }
    }
}
