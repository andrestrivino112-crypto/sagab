package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.ActualizarMatriculaRequest;
import ec.edu.bellini.sagab.modules.students.dto.request.ConsultaMatriculasRequest;
import ec.edu.bellini.sagab.modules.students.dto.response.ConsultaMatriculaResponse;
import ec.edu.bellini.sagab.shared.exception.ReglaNegocioException;
import ec.edu.bellini.sagab.modules.students.dto.response.EstudianteResponses.EstudianteMatriculado;
import ec.edu.bellini.sagab.shared.dto.response.PaginaResponse;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResumenResponse;
import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.students.mapper.MatriculaMapper;
import ec.edu.bellini.sagab.modules.students.repository.ConsultaMatriculaMapper;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.identity.service.AccesoMatriculaService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;

@Service
public class GestionMatriculaService implements GestionMatriculas {
    private final EstudianteRepository estudiantes;
    private final ConsultaMatriculaMapper consultas;
    private final AccesoMatriculaService acceso;

    public GestionMatriculaService(EstudianteRepository estudiantes, ConsultaMatriculaMapper consultas,
                                   AccesoMatriculaService acceso) {
        this.estudiantes = estudiantes;
        this.consultas = consultas;
        this.acceso = acceso;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PaginaResponse<MatriculaResumenResponse> listar(ConsultaMatriculasRequest consulta) {
        long total = consultas.contar(consulta);
        int tamano = consulta.tamano();
        return PaginaResponse.de(consultas.listar(consulta), consulta.pagina(), tamano, total);
    }

    @Override
    @Transactional(readOnly = true)
    public EstudianteMatriculado ficha(long id) {
        return estudiantes.fichaActiva(id).map(MatriculaMapper::ficha)
                .orElseThrow(() -> new NoSuchElementException("Matrícula no disponible"));
    }

    @Override
    @Transactional(readOnly = true)
    public ConsultaMatriculaResponse porCodigo(String codigo) {
        String buscado = codigo == null ? "" : codigo.strip().toUpperCase(java.util.Locale.ROOT);
        if (!buscado.matches("EST-\\d{4,9}")) {
            throw new ReglaNegocioException("codigo", "El código debe tener el formato EST-0001.");
        }
        Estudiante e = estudiantes.findByCodigo(buscado)
                .orElseThrow(() -> new NoSuchElementException("No existe un estudiante con ese código."));
        var paralelo = e.getParalelo();
        return new ConsultaMatriculaResponse(e.getCodigo(), e.getNombres(), e.getApellidos(),
                paralelo == null ? "" : paralelo.getNivel(), paralelo == null ? "" : paralelo.getSeccion(),
                paralelo == null ? "" : paralelo.getAnioLectivo(), e.isActivo(), e.getOrigen().name());
    }

    @Override
    @Transactional
    public EstudianteMatriculado actualizar(long id, ActualizarMatriculaRequest datos) {
        Estudiante estudiante = estudiantes.findByIdForUpdate(id).filter(Estudiante::isActivo)
                .orElseThrow(() -> new NoSuchElementException("Matrícula no disponible"));
        estudiante.setDireccion(datos.direccion());
        estudiante.setContactoEmergencia(datos.contactoEmergencia());
        estudiante.setTelefono(opcional(datos.telefonoEstudiante()));
        estudiante.setInstitucionProcedencia(opcional(datos.institucionProcedencia()));
        estudiante.setTipoSangre(opcional(datos.tipoSangre()));
        estudiante.setCondicionMedica(opcional(datos.condicionMedica()));
        if (estudiante.getUsuario() != null) {
            acceso.actualizarTelefono(estudiante.getUsuario().getId(), estudiante.getTelefono());
        }
        estudiantes.flush();
        return ficha(id);
    }

    @Override
    @Transactional
    public void retirar(long id) {
        Estudiante estudiante = estudiantes.findByIdForUpdate(id)
                .orElseThrow(() -> new NoSuchElementException("Matrícula no disponible"));
        if (!estudiante.isActivo()) return;
        if (estudiante.getUsuario() != null) acceso.retirar(estudiante.getUsuario().getId());
        estudiante.setActivo(false);
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }
}
