package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.academic.entity.Paralelo;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.students.entity.Representante;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

/** Genera la ficha administrativa completa de la matrícula, sin exponer credenciales. */
@Service
public class MatriculaPdfService {

    private static final Color AZUL = new Color(31, 78, 121);
    private static final Color AZUL_CLARO = new Color(234, 242, 251);
    private static final Color GRIS = new Color(86, 101, 119);
    private static final Color GRIS_CLARO = new Color(246, 248, 251);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Map<String, String> DOCUMENTOS = documentos();

    private final EstudianteRepository estudiantes;
    private final String nombreInstitucion;

    public MatriculaPdfService(EstudianteRepository estudiantes,
                               @Value("${sagab.institucion.nombre:Institución educativa}")
                               String nombreInstitucion) {
        this.estudiantes = estudiantes;
        this.nombreInstitucion = nombreInstitucion;
    }

    @Transactional(readOnly = true)
    public byte[] generar(Long idEstudiante) {
        Estudiante estudiante = estudiantes.findById(idEstudiante)
                .orElseThrow(() -> new NoSuchElementException("El estudiante no existe"));

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try {
            Document documento = new Document(PageSize.A4, 38, 38, 36, 42);
            PdfWriter.getInstance(documento, salida);
            documento.open();
            documento.add(encabezado(estudiante));
            documento.add(separador(10));
            documento.add(seccion("Datos del estudiante"));
            documento.add(tablaDatos(new String[][]{
                    {"Nombres completos", estudiante.nombreCompleto()},
                    {"Cédula", estudiante.getCedula()},
                    {"Fecha de nacimiento", estudiante.getFechaNacimiento() != null ? estudiante.getFechaNacimiento().format(FECHA) : null},
                    {"Género", genero(estudiante.getGenero())},
                    {"Teléfono", estudiante.getTelefono()},
                    {"Código institucional", estudiante.getCodigo()}
            }));

            documento.add(separador(8));
            documento.add(seccion("Información académica"));
            documento.add(tablaDatos(new String[][]{
                    {"Curso", estudiante.getParalelo() != null ? estudiante.getParalelo().getNivel() : null},
                    {"Paralelo", estudiante.getParalelo() != null ? estudiante.getParalelo().getSeccion() : null},
                    {"Año lectivo", estudiante.getParalelo() != null ? estudiante.getParalelo().getAnioLectivo() : null},
                    {"Fecha de matrícula", estudiante.getCreadoEn() != null ? estudiante.getCreadoEn().toLocalDate().format(FECHA) : null},
                    {"Institución de procedencia", estudiante.getInstitucionProcedencia()},
                    {"Estado", estudiante.isActivo() ? "Matrícula activa" : "Matrícula inactiva"}
            }));

            documento.add(separador(8));
            documento.add(seccion("Salud y contacto de emergencia"));
            documento.add(tablaDatos(new String[][]{
                    {"Tipo de sangre", estudiante.getTipoSangre()},
                    {"Condición médica / alergias", estudiante.getCondicionMedica()},
                    {"Contacto de emergencia", estudiante.getContactoEmergencia()},
                    {"Dirección domiciliaria", direccion(estudiante)}
            }));

            documento.add(separador(8));
            documento.add(seccion("Padre, madre o representante registrado"));
            documento.add(tablaDatos(new String[][]{
                    {"Nombres completos", nombreRepresentante(estudiante)},
                    {"Cédula", cedulaRepresentante(estudiante)},
                    {"Parentesco", parentesco(estudiante)},
                    {"Correo electrónico", emailRepresentante(estudiante)},
                    {"Teléfono", telefonoRepresentante(estudiante)}
            }));

            documento.add(separador(8));
            documento.add(seccion("Documentos entregados"));
            documento.add(documentosEntregados(estudiante.getDocumentosEntregados()));
            documento.add(separador(26));
            documento.add(firmas());
            documento.close();
        } catch (DocumentException e) {
            throw new IllegalStateException("No se pudo generar la ficha de matrícula", e);
        }
        return salida.toByteArray();
    }

    private PdfPTable encabezado(Estudiante estudiante) {
        PdfPTable tabla = new PdfPTable(new float[]{0.75f, 3.25f});
        tabla.setWidthPercentage(100);

        PdfPCell sello = new PdfPCell(new Phrase("SAGAB", fuente(15, Font.BOLD, Color.WHITE)));
        sello.setBackgroundColor(AZUL);
        sello.setBorder(Rectangle.NO_BORDER);
        sello.setHorizontalAlignment(Element.ALIGN_CENTER);
        sello.setVerticalAlignment(Element.ALIGN_MIDDLE);
        sello.setFixedHeight(58f);
        tabla.addCell(sello);

        PdfPCell titulo = new PdfPCell();
        titulo.setBorder(Rectangle.NO_BORDER);
        titulo.setPaddingLeft(14f);
        titulo.setVerticalAlignment(Element.ALIGN_MIDDLE);
        Paragraph texto = new Paragraph();
        texto.add(new Phrase(nombreInstitucion + "\n", fuente(13, Font.BOLD, AZUL)));
        texto.add(new Phrase("Ficha completa de matrícula\n", fuente(11, Font.BOLD, Color.DARK_GRAY)));
        texto.add(new Phrase(estudiante.getCodigo() + " · " + estudiante.nombreCompleto(), fuente(8, Font.NORMAL, GRIS)));
        titulo.addElement(texto);
        tabla.addCell(titulo);
        return tabla;
    }

    private Paragraph seccion(String texto) {
        Paragraph titulo = new Paragraph(texto, fuente(10, Font.BOLD, AZUL));
        titulo.setSpacingAfter(4f);
        return titulo;
    }

    private PdfPTable tablaDatos(String[][] filas) {
        PdfPTable tabla = new PdfPTable(new float[]{1.4f, 2.1f, 1.4f, 2.1f});
        tabla.setWidthPercentage(100);
        for (int i = 0; i < filas.length; i += 2) {
            agregarDato(tabla, filas[i][0], filas[i][1]);
            if (i + 1 < filas.length) agregarDato(tabla, filas[i + 1][0], filas[i + 1][1]);
            else {
                PdfPCell vacia = new PdfPCell(new Phrase(""));
                vacia.setColspan(2);
                vacia.setBorder(Rectangle.NO_BORDER);
                tabla.addCell(vacia);
            }
        }
        return tabla;
    }

    private void agregarDato(PdfPTable tabla, String etiqueta, String valor) {
        PdfPCell nombre = new PdfPCell(new Phrase(etiqueta, fuente(7, Font.BOLD, GRIS)));
        nombre.setBackgroundColor(AZUL_CLARO);
        nombre.setBorderColor(Color.WHITE);
        nombre.setPadding(6f);
        tabla.addCell(nombre);

        PdfPCell dato = new PdfPCell(new Phrase(valor(valor), fuente(8, Font.NORMAL, Color.BLACK)));
        dato.setBackgroundColor(GRIS_CLARO);
        dato.setBorderColor(Color.WHITE);
        dato.setPadding(6f);
        tabla.addCell(dato);
    }

    private PdfPTable documentosEntregados(String registrados) {
        PdfPTable tabla = new PdfPTable(2);
        tabla.setWidthPercentage(100);
        for (Map.Entry<String, String> documento : DOCUMENTOS.entrySet()) {
            boolean entregado = contieneDocumento(registrados, documento.getKey());
            PdfPCell celda = new PdfPCell(new Phrase((entregado ? "ENTREGADO · " : "PENDIENTE · ") + documento.getValue(),
                    fuente(8, entregado ? Font.BOLD : Font.NORMAL, entregado ? new Color(27, 120, 75) : GRIS)));
            celda.setBackgroundColor(entregado ? new Color(236, 250, 242) : GRIS_CLARO);
            celda.setBorderColor(Color.WHITE);
            celda.setPadding(7f);
            tabla.addCell(celda);
        }
        return tabla;
    }

    private PdfPTable firmas() {
        PdfPTable tabla = new PdfPTable(2);
        tabla.setWidthPercentage(100);
        for (String firma : new String[]{"Firma de Secretaría", "Firma del representante"}) {
            PdfPCell celda = new PdfPCell(new Phrase("_______________________________\n" + firma,
                    fuente(8, Font.NORMAL, GRIS)));
            celda.setBorder(Rectangle.NO_BORDER);
            celda.setHorizontalAlignment(Element.ALIGN_CENTER);
            celda.setPaddingTop(18f);
            tabla.addCell(celda);
        }
        return tabla;
    }

    private Paragraph separador(float espacio) {
        Paragraph p = new Paragraph(" ");
        p.setSpacingAfter(espacio);
        return p;
    }

    private Font fuente(float tamano, int estilo, Color color) {
        return FontFactory.getFont(FontFactory.HELVETICA, tamano, estilo, color);
    }

    private String valor(String texto) {
        return texto == null || texto.isBlank() ? "No registrado" : texto.trim();
    }

    private String genero(String codigo) {
        if ("M".equals(codigo)) return "Masculino";
        if ("F".equals(codigo)) return "Femenino";
        if ("O".equals(codigo)) return "Otro";
        return null;
    }

    private boolean contieneDocumento(String registrados, String codigo) {
        if (registrados == null) return false;
        for (String item : registrados.split(",")) {
            if (codigo.equals(item.trim())) return true;
        }
        return false;
    }

    private String nombreRepresentante(Estudiante estudiante) {
        String directo = valorCompuesto(estudiante.getRepresentanteNombres(), estudiante.getRepresentanteApellidos());
        if (directo != null) return directo;
        Usuario usuario = usuarioRepresentante(estudiante);
        return usuario != null ? usuario.nombreCompleto() : null;
    }

    private String cedulaRepresentante(Estudiante estudiante) {
        if (estudiante.getRepresentanteCedula() != null) return estudiante.getRepresentanteCedula();
        Usuario usuario = usuarioRepresentante(estudiante);
        return usuario != null ? usuario.getCedula() : null;
    }

    private String emailRepresentante(Estudiante estudiante) {
        if (estudiante.getRepresentanteEmail() != null) return estudiante.getRepresentanteEmail();
        Usuario usuario = usuarioRepresentante(estudiante);
        return usuario != null ? usuario.getEmail() : null;
    }

    private String telefonoRepresentante(Estudiante estudiante) {
        if (estudiante.getRepresentanteTelefono() != null) return estudiante.getRepresentanteTelefono();
        Usuario usuario = usuarioRepresentante(estudiante);
        return usuario != null ? usuario.getTelefono() : null;
    }

    private String parentesco(Estudiante estudiante) {
        if (estudiante.getParentesco() != null) return estudiante.getParentesco();
        Representante representante = estudiante.getRepresentante();
        return representante != null ? representante.getParentesco() : null;
    }

    private String direccion(Estudiante estudiante) {
        if (estudiante.getDireccion() != null) return estudiante.getDireccion();
        Representante representante = estudiante.getRepresentante();
        return representante != null ? representante.getDireccion() : null;
    }

    private Usuario usuarioRepresentante(Estudiante estudiante) {
        Representante representante = estudiante.getRepresentante();
        return representante != null ? representante.getUsuario() : null;
    }

    private String valorCompuesto(String nombres, String apellidos) {
        String compuesto = ((apellidos != null ? apellidos : "") + " " + (nombres != null ? nombres : "")).trim();
        return compuesto.isBlank() ? null : compuesto;
    }

    private static Map<String, String> documentos() {
        Map<String, String> documentos = new LinkedHashMap<>();
        documentos.put("cedula_est", "Copia de cédula del estudiante");
        documentos.put("partida", "Partida de nacimiento");
        documentos.put("foto", "Foto tamaño carnet");
        documentos.put("conducta", "Certificado de conducta");
        return documentos;
    }
}
