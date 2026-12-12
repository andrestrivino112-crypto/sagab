package ec.edu.bellini.sagab.modules.students.repository;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** SQL parametrizado por lotes; participa en la transacción del servicio. */
@Repository
public class CargaMasivaMatriculaRepository {
    private static final int LOTE = 1000;

    /** Registro ya validado, con su paralelo resuelto. */
    public record Ficha(MatriculaRequest datos, int idParalelo) {}

    private final JdbcTemplate jdbc;

    public CargaMasivaMatriculaRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Set<String> cedulasRegistradas(List<String> cedulas) {
        Set<String> encontradas = new HashSet<>();
        for (int i = 0; i < cedulas.size(); i += LOTE * 10) {
            String[] lote = cedulas.subList(i, Math.min(i + LOTE * 10, cedulas.size())).toArray(String[]::new);
            encontradas.addAll(jdbc.query("""
                    SELECT cedula FROM sagab.estudiante WHERE cedula = ANY (?)
                    UNION SELECT cedula FROM sagab.usuario WHERE cedula = ANY (?)
                    """, ps -> {
                var arreglo = ps.getConnection().createArrayOf("varchar", lote);
                ps.setArray(1, arreglo);
                ps.setArray(2, arreglo);
            }, (rs, n) -> rs.getString(1)));
        }
        return encontradas;
    }

    public void insertar(List<Ficha> fichas) {
        jdbc.batchUpdate("""
                INSERT INTO sagab.estudiante (codigo, cedula, nombres, apellidos, fecha_nacimiento, genero,
                  id_paralelo, telefono, tipo_sangre, condicion_medica, institucion_procedencia,
                  contacto_emergencia, documentos_entregados, representante_nombres, representante_apellidos,
                  representante_cedula, parentesco, representante_email, representante_telefono, direccion, origen)
                SELECT 'EST-' || lpad(s.n, greatest(4, length(s.n)), '0'),
                  ?,?,?,?,?,?,?,?,?,?,?,'cedula_est,partida,foto,conducta',?,?,?,?,?,?,?,'SOAP_EXTERNO'
                FROM (SELECT nextval('sagab.estudiante_codigo_seq')::text AS n) s
                """, fichas, LOTE, (ps, ficha) -> {
            MatriculaRequest r = ficha.datos();
            ps.setString(1, r.estudianteCedula());
            ps.setString(2, r.estudianteNombres().trim());
            ps.setString(3, r.estudianteApellidos().trim());
            ps.setDate(4, Date.valueOf(r.fechaNacimiento()));
            ps.setString(5, r.genero());
            ps.setInt(6, ficha.idParalelo());
            ps.setString(7, r.telefonoEstudiante() == null || r.telefonoEstudiante().isBlank() ? null : r.telefonoEstudiante());
            ps.setString(8, r.tipoSangre());
            ps.setString(9, r.condicionMedica());
            ps.setString(10, r.institucionProcedencia());
            ps.setString(11, r.contactoEmergencia());
            ps.setString(12, r.representanteNombres().trim());
            ps.setString(13, r.representanteApellidos().trim());
            ps.setString(14, r.representanteCedula());
            ps.setString(15, r.parentesco().trim());
            ps.setString(16, r.representanteEmail().toLowerCase().trim());
            ps.setString(17, r.representanteTelefono());
            ps.setString(18, r.direccion().trim());
        });
    }
}
