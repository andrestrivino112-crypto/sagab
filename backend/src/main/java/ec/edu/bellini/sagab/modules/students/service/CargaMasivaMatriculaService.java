package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.academic.repository.ParaleloRepository;
import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;
import ec.edu.bellini.sagab.modules.students.repository.CargaMasivaMatriculaRepository;
import ec.edu.bellini.sagab.modules.students.repository.CargaMasivaMatriculaRepository.Ficha;
import ec.edu.bellini.sagab.shared.utils.CedulaEcuatoriana;
import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/** Valida todo el envío antes de escribir. Los errores indican posición y campo, nunca el valor. */
@Service
public class CargaMasivaMatriculaService implements CargaMasivaMatriculas {
    private static final int MAX_ERRORES = 10;
    private static final Set<String> DOCUMENTOS = Set.of("cedula_est", "partida", "foto", "conducta");

    private final CargaMasivaMatriculaRepository repository;
    private final ParaleloRepository paralelos;
    private final Validator validator;
    private final int maximo;

    public CargaMasivaMatriculaService(CargaMasivaMatriculaRepository repository, ParaleloRepository paralelos,
                                       Validator validator,
                                       @Value("${sagab.soap.carga-masiva.maximo:100000}") int maximo) {
        this.repository = repository;
        this.paralelos = paralelos;
        this.validator = validator;
        this.maximo = maximo;
    }

    @Override
    @Transactional
    public int cargar(List<MatriculaRequest> estudiantes) {
        if (estudiantes == null || estudiantes.isEmpty() || estudiantes.size() > maximo) {
            throw new IllegalArgumentException("Envíe entre 1 y " + maximo + " estudiantes.");
        }
        Map<String, Integer> idsParalelo = paralelos.findAll().stream().collect(Collectors.toMap(
                p -> clave(p.getNivel(), p.getSeccion(), p.getAnioLectivo()), p -> p.getId()));
        Set<String> registradas = repository.cedulasRegistradas(
                estudiantes.stream().map(MatriculaRequest::estudianteCedula).toList());
        Set<String> enviadas = new HashSet<>();
        List<String> errores = new ArrayList<>();
        List<Ficha> fichas = new ArrayList<>(estudiantes.size());

        for (int i = 0; i < estudiantes.size() && errores.size() < MAX_ERRORES; i++) {
            MatriculaRequest r = estudiantes.get(i);
            Integer paralelo = idsParalelo.get(clave(r.nivel(), r.seccion(), r.anioLectivo()));
            String error = revisar(r, paralelo, registradas, enviadas);
            if (error != null) errores.add("Estudiante " + (i + 1) + ": " + error);
            else fichas.add(new Ficha(r, paralelo));
        }
        if (!errores.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", errores) + ". No se guardó ninguna matrícula.");
        }
        repository.insertar(fichas);
        return fichas.size();
    }

    private String revisar(MatriculaRequest r, Integer paralelo, Set<String> registradas, Set<String> enviadas) {
        var violaciones = validator.validate(r);
        if (!violaciones.isEmpty()) {
            return violaciones.stream().map(v -> v.getPropertyPath().toString()).distinct().sorted().collect(Collectors.joining(", ")) + " no válido";
        }
        if (!CedulaEcuatoriana.esValida(r.estudianteCedula())) return "cédula del estudiante inválida";
        if (!CedulaEcuatoriana.esValida(r.representanteCedula())) return "cédula del representante inválida";
        if (r.estudianteCedula().equals(r.representanteCedula())) return "las dos cédulas no pueden ser iguales";
        if (r.documentos().size() != DOCUMENTOS.size() || !DOCUMENTOS.equals(new HashSet<>(r.documentos()))) {
            return "faltan documentos requeridos";
        }
        if (!ReglasMatricula.edadPermitida(r.fechaNacimiento())) return "fechaNacimiento fuera del rango de edad";
        if (paralelo == null) return "el paralelo seleccionado no existe";
        if (!enviadas.add(r.estudianteCedula())) return "cédula repetida en el envío";
        if (registradas.contains(r.estudianteCedula())) return "cédula ya registrada";
        return null;
    }

    private static String clave(String nivel, String seccion, String anio) {
        return nivel + "|" + seccion + "|" + anio;
    }
}
