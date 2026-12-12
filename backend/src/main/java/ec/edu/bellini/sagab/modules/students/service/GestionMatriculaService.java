package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.ActualizarMatriculaRequest;
import ec.edu.bellini.sagab.modules.students.dto.request.ConsultaMatriculasRequest;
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
public class GestionMatriculaService {
    private final EstudianteRepository estudiantes;
    private final ConsultaMatriculaMapper consultas;
    private final AccesoMatriculaService acceso;

    public GestionMatriculaService(EstudianteRepository estudiantes, ConsultaMatriculaMapper consultas,
                                   AccesoMatriculaService acceso) {
        this.estudiantes = estudiantes;
        this.consultas = consultas;
        this.acceso = acceso;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PaginaResponse<MatriculaResumenResponse> listar(ConsultaMatriculasRequest consulta) {
        long total = consultas.contar(consulta);
        int tamano = consulta.tamano();
        return PaginaResponse.de(consultas.listar(consulta), consulta.pagina(), tamano, total);
    }

    @Transactional(readOnly = true)
    public EstudianteMatriculado ficha(long id) {
        return estudiantes.fichaActiva(id).map(MatriculaMapper::ficha)
                .orElseThrow(() -> new NoSuchElementException("Matrícula no disponible"));
    }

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
