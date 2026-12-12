package ec.edu.bellini.sagab.modules.payments.service;

import ec.edu.bellini.sagab.modules.payments.dto.PaymentAutomationDtos.BankRow;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

/** CSV normalizado, acotado y sin inferencias monetarias ambiguas. */
@Component
public class BankCsvParser {
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    public static final int MAX_ROWS = 5000;
    private static final List<String> HEADER = List.of("identificador","fecha","valor","moneda","referencia","codigo_estudiante");

    public List<BankRow> parse(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > MAX_BYTES) throw new IllegalArgumentException("El CSV debe contener hasta 2 MB.");
        String csv;
        try {
            csv = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            throw new IllegalArgumentException("El CSV debe estar codificado en UTF-8.");
        }
        if (csv.startsWith("\uFEFF")) csv = csv.substring(1);
        if (csv.indexOf('\0') >= 0) throw new IllegalArgumentException("CSV inválido.");
        List<List<String>> rows = read(csv);
        if (rows.isEmpty() || !rows.get(0).equals(HEADER)) {
            throw new IllegalArgumentException("Cabecera requerida: identificador,fecha,valor,moneda,referencia,codigo_estudiante");
        }
        if (rows.size() < 2 || rows.size() > MAX_ROWS + 1) throw new IllegalArgumentException("El CSV debe contener entre 1 y 5000 movimientos.");
        List<BankRow> result = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i=1; i<rows.size(); i++) {
            List<String> row = rows.get(i);
            try {
                if (row.size() != 6) throw new IllegalArgumentException();
                String id = text(row.get(0),100,false);
                LocalDate date = LocalDate.parse(row.get(1));
                if (date.isAfter(LocalDate.now()) || !row.get(2).matches("[0-9]{1,6}(\\.[0-9]{1,2})?")) throw new IllegalArgumentException();
                BigDecimal value = new BigDecimal(row.get(2));
                if (value.signum() <= 0 || !row.get(3).equals("USD") || !ids.add(id)) throw new IllegalArgumentException();
                result.add(new BankRow(id,date,value,"USD",text(row.get(4),100,false),text(row.get(5),15,true)));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Fila " + (i+1) + " inválida: use ID único, fecha ISO no futura, valor positivo con punto decimal, USD y referencia.");
            }
        }
        return List.copyOf(result);
    }

    private String text(String value, int max, boolean optional) {
        String trimmed = value.trim();
        if ((!optional && trimmed.isEmpty()) || trimmed.length()>max || trimmed.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Comillas dobles escapadas y CRLF; rechaza filas/celdas enormes y comillas mal formadas. */
    private List<List<String>> read(String csv) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted=false, closed=false;
        for (int i=0;i<csv.length();i++) {
            char c=csv.charAt(i);
            if (quoted) {
                if (c=='"') {
                    if (i+1<csv.length() && csv.charAt(i+1)=='"') { cell.append('"'); i++; }
                    else { quoted=false; closed=true; }
                } else cell.append(c);
            } else if (c=='"') {
                if (cell.length()!=0 || closed) throw new IllegalArgumentException("Comillas CSV inválidas.");
                quoted=true;
            } else if (c==',' || c=='\r' || c=='\n') {
                row.add(cell.toString()); cell.setLength(0); closed=false;
                if (c!=',') {
                    if (!(row.size()==1 && row.get(0).isEmpty())) rows.add(List.copyOf(row));
                    row.clear();
                    if(c=='\r' && i+1<csv.length() && csv.charAt(i+1)=='\n') i++;
                }
            } else {
                if (closed) throw new IllegalArgumentException("Contenido después de comillas CSV.");
                cell.append(c);
            }
            if (cell.length()>500 || row.size()>6 || rows.size()>MAX_ROWS+1) throw new IllegalArgumentException("El CSV excede los límites permitidos.");
        }
        if (quoted) throw new IllegalArgumentException("Comillas CSV sin cerrar.");
        if (cell.length()>0 || !row.isEmpty() || closed) { row.add(cell.toString()); rows.add(List.copyOf(row)); }
        return rows;
    }
}
