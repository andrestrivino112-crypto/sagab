package ec.edu.bellini.sagab.modules.evaluations.service;

import ec.edu.bellini.sagab.modules.evaluations.dto.EvaluationDtos.*;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.*;
import java.util.function.BiPredicate;

/** Estrategias pequeñas por tipo: añadir otro corrector no modifica el cálculo académico. */
@Component
public class EvaluationGrading {
    public record Correccion(Map<String,BigDecimal> puntos,List<String> pendientes) {}
    private final Map<Tipo,BiPredicate<Pregunta,List<String>>> correctores=new EnumMap<>(Tipo.class);
    public EvaluationGrading() {
        BiPredicate<Pregunta,List<String>> seleccion=(p,r)->new HashSet<>(r).equals(new HashSet<>(p.correctas()));
        for(Tipo t:List.of(Tipo.OPCION_UNICA,Tipo.SELECCION_MULTIPLE,Tipo.VERDADERO_FALSO,Tipo.IMAGEN,Tipo.RELACIONAR))
            correctores.put(t,seleccion);
        correctores.put(Tipo.ORDENAR,(p,r)->r.equals(p.correctas()));
        for(Tipo t:List.of(Tipo.RESPUESTA_CORTA,Tipo.FORMULA)) correctores.put(t,(p,r)->r.size()==1
            && p.correctas().stream().anyMatch(c->normalizar(c,p).equals(normalizar(r.get(0),p))));
        correctores.put(Tipo.COMPLETAR,(p,r)->{
            if(r.size()!=p.correctas().size()) return false;
            for(int i=0;i<r.size();i++) if(!normalizar(r.get(i),p).equals(normalizar(p.correctas().get(i),p))) return false;
            return true;
        });
    }
    private static String normalizar(String v,Pregunta p) {
        String n=Normalizer.normalize(v.trim(),Normalizer.Form.NFC);
        return p.sensibleMayusculas()?n:n.toLowerCase(Locale.ROOT);
    }
    public void validar(List<Pregunta> preguntas,boolean publicando) {
        if(preguntas==null || preguntas.size()>100 || (publicando && preguntas.isEmpty()))
            throw new IllegalArgumentException("La evaluación debe tener entre 1 y 100 preguntas al publicarse");
        Set<String> ids=new HashSet<>();
        for(Pregunta p:preguntas) {
            if(!ids.add(p.id())) throw new IllegalArgumentException("Los identificadores de pregunta no pueden repetirse");
            if(!publicando) continue;
            Set<String> opciones=new HashSet<>();
            for(Opcion o:p.opciones()) if(!opciones.add(o.id())) throw new IllegalArgumentException("Las opciones deben tener identificadores únicos");
            if(p.tipo()==Tipo.RESPUESTA_LARGA || p.tipo()==Tipo.ARCHIVO) {
                if(!p.correctas().isEmpty()) throw new IllegalArgumentException("Las preguntas de revisión humana no llevan respuesta automática");
                continue;
            }
            if(p.correctas().isEmpty()) throw new IllegalArgumentException("Falta la clave de corrección de una pregunta");
            if(List.of(Tipo.OPCION_UNICA,Tipo.SELECCION_MULTIPLE,Tipo.VERDADERO_FALSO,Tipo.IMAGEN,Tipo.ORDENAR).contains(p.tipo())) {
                if(opciones.size()<2 || !opciones.containsAll(p.correctas()) || new HashSet<>(p.correctas()).size()!=p.correctas().size())
                    throw new IllegalArgumentException("Las respuestas correctas deben referirse a opciones válidas sin duplicados");
                if(p.tipo()!=Tipo.SELECCION_MULTIPLE && p.tipo()!=Tipo.ORDENAR && p.correctas().size()!=1)
                    throw new IllegalArgumentException("La pregunta requiere exactamente una respuesta correcta");
                if(p.tipo()==Tipo.ORDENAR && p.correctas().size()!=opciones.size())
                    throw new IllegalArgumentException("Debe definir el orden de todos los elementos");
                if(p.tipo()==Tipo.VERDADERO_FALSO && opciones.size()!=2)
                    throw new IllegalArgumentException("Verdadero o falso necesita dos opciones");
                if(p.tipo()==Tipo.IMAGEN && p.idImagen()==null) throw new IllegalArgumentException("Falta la imagen de la pregunta");
            }
            if(p.tipo()==Tipo.RELACIONAR) {
                Set<String> derecha=new HashSet<>();p.columnaDerecha().forEach(o->derecha.add(o.id()));
                if(opciones.size()<2 || derecha.size()!=p.columnaDerecha().size() || p.correctas().size()!=opciones.size())
                    throw new IllegalArgumentException("Defina ambas columnas y una relación por elemento");
                Set<String> usados=new HashSet<>();
                for(String par:p.correctas()) {
                    String[] partes=par.split(":",-1);
                    if(partes.length!=2 || !opciones.contains(partes[0]) || !derecha.contains(partes[1]) || !usados.add(partes[0]))
                        throw new IllegalArgumentException("Relación de columnas inválida");
                }
            }
            if(p.tipo()==Tipo.COMPLETAR && p.correctas().stream().anyMatch(String::isBlank))
                throw new IllegalArgumentException("Defina la solución de cada espacio");
        }
        if(total(preguntas).compareTo(new BigDecimal("999.99"))>0)
            throw new IllegalArgumentException("El puntaje total no puede superar 999.99");
    }
    public Correccion corregir(List<Pregunta> preguntas,Map<String,List<String>> respuestas) {
        Map<String,BigDecimal> puntos=new LinkedHashMap<>();List<String> pendientes=new ArrayList<>();
        for(Pregunta p:preguntas) {
            List<String> r=respuestas.getOrDefault(p.id(),List.of());
            boolean vacia=r.isEmpty() || r.stream().allMatch(String::isBlank);
            if(!vacia && !correctores.containsKey(p.tipo())) pendientes.add(p.id());
            else puntos.put(p.id(),!vacia && correctores.get(p.tipo()).test(p,r)?p.puntos():BigDecimal.ZERO);
        }
        return new Correccion(puntos,pendientes);
    }
    public BigDecimal total(List<Pregunta> p) { return p.stream().map(Pregunta::puntos).reduce(BigDecimal.ZERO,BigDecimal::add); }
    public BigDecimal nota(BigDecimal puntos,BigDecimal total) {
        return puntos.multiply(BigDecimal.TEN).divide(total,2,RoundingMode.HALF_UP).max(BigDecimal.ONE);
    }
}
