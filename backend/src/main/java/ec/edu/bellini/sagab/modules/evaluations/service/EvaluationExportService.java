package ec.edu.bellini.sagab.modules.evaluations.service;

import ec.edu.bellini.sagab.modules.students.entity.Estudiante;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.EvaluationResponses.Resultados;
import org.springframework.stereotype.Service;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

@Service
public class EvaluationExportService {
    public byte[] csv(Resultados r) {
        StringBuilder b=new StringBuilder("\uFEFFEstudiante,Estado,Intentos,Segundos,Nota,Revisiones pendientes\r\n");
        r.estudiantes().forEach(e->b.append(celda(e.estudiante())).append(',').append(celda(e.estado())).append(',')
            .append(e.intentos()).append(',').append(e.segundosUtilizados()==null?"":e.segundosUtilizados()).append(',')
            .append(e.nota()==null?"":e.nota()).append(',').append(e.pendientes()).append("\r\n"));
        return b.toString().getBytes(StandardCharsets.UTF_8);
    }
    private String celda(String s) {
        String seguro=s.matches("^[\\s]*[=+@-].*")?"'"+s:s;
        return "\""+seguro.replace("\"","\"\"")+"\"";
    }
    public byte[] pdf(Resultados r) {
        try {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();Document d=new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(d,bytes);d.open();d.add(new Paragraph(r.titulo(),FontFactory.getFont(FontFactory.HELVETICA_BOLD,16)));
            d.add(new Paragraph("Promedio de notas definitivas: "+(r.promedio()==null?"Pendiente":r.promedio()+" / 10")));
            d.add(new Paragraph(" "));PdfPTable t=new PdfPTable(5);t.setWidthPercentage(100);
            for(String h:new String[]{"Estudiante","Estado","Intentos","Nota / 10","Por revisar"})t.addCell(h);
            r.estudiantes().forEach(e->{t.addCell(e.estudiante());t.addCell(e.estado());t.addCell(String.valueOf(e.intentos()));
                t.addCell(e.nota()==null?"Pendiente":e.nota().toPlainString());t.addCell(String.valueOf(e.pendientes()));});
            d.add(t);d.close();return bytes.toByteArray();
        } catch(DocumentException e) { throw new IllegalStateException("No se pudo generar el reporte de evaluaciones",e); }
    }
}
