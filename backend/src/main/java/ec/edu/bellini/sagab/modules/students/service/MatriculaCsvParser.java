package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * CSV de matrículas: UTF-8, separado por coma o punto y coma (según la cabecera).
 * Las columnas se llaman igual que los campos de {@link MatriculaRequest}; los
 * documentos entregados se separan con {@code |}. Solo convierte texto: las reglas
 * de negocio las aplican Bean Validation y {@link MatriculaService}.
 */
@Component
public class MatriculaCsvParser {
    public static final int MAX_BYTES = 200 * 1024;
    public static final int MAX_FILAS = 100;
    static final List<String> CABECERA = Arrays.stream(MatriculaRequest.class.getRecordComponents())
            .map(c -> c.getName()).toList();

    public List<MatriculaRequest> parse(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw new IllegalArgumentException("Adjunte un CSV de hasta 200 KB.");
        }
        String csv = decodificar(bytes);
        int finCabecera = csv.indexOf('\n');
        String primeraLinea = finCabecera < 0 ? csv : csv.substring(0, finCabecera);
        List<List<String>> filas = leer(csv, primeraLinea.indexOf(';') >= 0 ? ';' : ',');
        if (filas.isEmpty() || !filas.get(0).equals(CABECERA)) {
            throw new IllegalArgumentException("Cabecera requerida: " + String.join(",", CABECERA));
        }
        if (filas.size() < 2 || filas.size() > MAX_FILAS + 1) {
            throw new IllegalArgumentException("El CSV debe contener entre 1 y " + MAX_FILAS + " estudiantes.");
        }
        List<MatriculaRequest> resultado = new ArrayList<>();
        for (int i = 1; i < filas.size(); i++) {
            resultado.add(convertir(filas.get(i), i + 1));
        }
        return List.copyOf(resultado);
    }

    private MatriculaRequest convertir(List<String> f, int numero) {
        if (f.size() != CABECERA.size()) {
            throw new IllegalArgumentException("Fila " + numero + ": se esperan " + CABECERA.size() + " columnas.");
        }
        LocalDate nacimiento;
        try {
            nacimiento = LocalDate.parse(f.get(3).trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Fila " + numero + ": fechaNacimiento debe tener el formato AAAA-MM-DD.");
        }
        String[] v = f.stream().map(String::trim).toArray(String[]::new);
        // Opcionales vacíos como null, igual que los envía el formulario individual.
        return new MatriculaRequest(v[0], v[1], v[2], nacimiento, v[4], v[5], v[6], v[7], opcional(v[8]), v[9],
                opcional(v[10]), opcional(v[11]), opcional(v[12]), v[13], v[14], v[15], v[16], v[17], v[18], v[19],
                v[20].isEmpty() ? List.of() : Arrays.stream(v[20].split("\\|")).map(String::trim).toList());
    }

    private static String opcional(String valor) {
        return valor.isEmpty() ? null : valor;
    }

    private String decodificar(byte[] bytes) {
        try {
            String texto = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
            if (texto.indexOf('\0') >= 0) throw new IllegalArgumentException("CSV inválido.");
            return texto.startsWith("﻿") ? texto.substring(1) : texto;
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("El CSV debe estar codificado en UTF-8.");
        }
    }

    /** Admite celdas entre comillas, comillas dobles escapadas y CRLF; ignora líneas vacías. */
    private List<List<String>> leer(String csv, char separador) {
        List<List<String>> filas = new ArrayList<>();
        List<String> fila = new ArrayList<>();
        StringBuilder celda = new StringBuilder();
        boolean entreComillas = false;
        boolean cerrada = false;
        for (int i = 0; i < csv.length(); i++) {
            char c = csv.charAt(i);
            if (entreComillas) {
                if (c != '"') celda.append(c);
                else if (i + 1 < csv.length() && csv.charAt(i + 1) == '"') { celda.append('"'); i++; }
                else { entreComillas = false; cerrada = true; }
            } else if (c == separador || c == '\r' || c == '\n') {
                fila.add(celda.toString());
                celda.setLength(0);
                cerrada = false;
                if (c != separador) {
                    agregar(filas, fila);
                    fila.clear();
                    if (c == '\r' && i + 1 < csv.length() && csv.charAt(i + 1) == '\n') i++;
                }
            } else if (cerrada || (c == '"' && celda.length() > 0)) {
                throw new IllegalArgumentException("El CSV tiene comillas mal formadas.");
            } else if (c == '"') {
                entreComillas = true;
            } else {
                celda.append(c);
            }
        }
        if (entreComillas) throw new IllegalArgumentException("El CSV tiene comillas sin cerrar.");
        fila.add(celda.toString());
        agregar(filas, fila);
        return filas;
    }

    /** Descarta las líneas en blanco, incluidas las de solo separadores que dejan las hojas de cálculo. */
    private void agregar(List<List<String>> filas, List<String> fila) {
        if (!fila.stream().allMatch(String::isBlank)) filas.add(List.copyOf(fila));
    }
}
