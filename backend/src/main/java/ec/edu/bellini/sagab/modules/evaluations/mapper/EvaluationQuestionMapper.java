package ec.edu.bellini.sagab.modules.evaluations.mapper;

import ec.edu.bellini.sagab.modules.evaluations.dto.EvaluationDtos.*;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.EvaluationResponses.PreguntaAlumno;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class EvaluationQuestionMapper {
    private EvaluationQuestionMapper() {}

    public static List<PreguntaAlumno> paraResolver(List<Pregunta> originales, long semilla,
                                                   boolean mezclarPreguntas, boolean mezclarOpciones) {
        var ordenadas = new ArrayList<>(originales);
        if (mezclarPreguntas) Collections.shuffle(ordenadas, new Random(semilla));
        return ordenadas.stream().map(q -> {
            var opciones = new ArrayList<>(q.opciones());
            if (mezclarOpciones || q.tipo() == Tipo.ORDENAR) {
                Collections.shuffle(opciones, new Random(semilla ^ q.id().hashCode()));
            }
            var derecha = new ArrayList<>(q.columnaDerecha());
            Collections.shuffle(derecha, new Random(semilla + q.id().hashCode()));
            return new PreguntaAlumno(q.id(), q.tipo(), q.enunciado(), q.seccion(), q.puntos(),
                    q.obligatoria(), q.formula(), q.idImagen(), opciones, derecha);
        }).toList();
    }
}
