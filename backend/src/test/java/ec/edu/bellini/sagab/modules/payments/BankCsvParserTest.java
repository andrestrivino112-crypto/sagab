package ec.edu.bellini.sagab.modules.payments;

import ec.edu.bellini.sagab.modules.payments.service.BankCsvParser;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

class BankCsvParserTest {
    private final BankCsvParser parser = new BankCsvParser();
    private final String header = "identificador,fecha,valor,moneda,referencia,codigo_estudiante\r\n";
    @Test void conservaDecimalesYComillasSinInferirFormatosAmbiguos() {
        var row = parser.parse(("\uFEFF"+header+"banco-1,2026-01-01,40.25,USD,\"ref, A\",EST-CI\r\n").getBytes(StandardCharsets.UTF_8)).get(0);
        assertEquals(new BigDecimal("40.25"),row.valor()); assertEquals("ref, A",row.referencia());
    }
    @Test void rechazaDuplicadosMontoInvalidoMonedaAjenaYFalsaCodificacion() {
        for (String row : new String[]{"id,2026-01-01,-1,USD,ref,", "id,2026-01-01,1.001,USD,ref,", "id,2026-01-01,1,EUR,ref,", "id,2099-01-01,1,USD,ref,"}) {
            assertThrows(IllegalArgumentException.class,()->parser.parse((header+row).getBytes(StandardCharsets.UTF_8)));
        }
        String same="id,2026-01-01,10,USD,ref,\n";
        assertThrows(IllegalArgumentException.class,()->parser.parse((header+same+same).getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalArgumentException.class,()->parser.parse(new byte[]{(byte)0xff}));
        assertThrows(IllegalArgumentException.class,()->parser.parse(new byte[BankCsvParser.MAX_BYTES+1]));
    }
    @Test void rechazaComillasAbiertasYColumnasExtras() {
        assertThrows(IllegalArgumentException.class,()->parser.parse((header+"\"sin cerrar").getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalArgumentException.class,()->parser.parse((header+"id,2026-01-01,1,USD,ref,EST,extra").getBytes(StandardCharsets.UTF_8)));
    }
}
