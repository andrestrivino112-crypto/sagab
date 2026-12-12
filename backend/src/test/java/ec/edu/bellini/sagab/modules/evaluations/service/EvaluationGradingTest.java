package ec.edu.bellini.sagab.modules.evaluations.service;

import ec.edu.bellini.sagab.modules.evaluations.dto.EvaluationDtos.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class EvaluationGradingTest {
    private final EvaluationGrading grading = new EvaluationGrading();
    private Pregunta pregunta(Tipo tipo, List<String> correctas) {
        return new Pregunta("q", tipo, "Pregunta de prueba", "", new BigDecimal("2.50"), true, "", null,
                List.of(new Opcion("a", "A"), new Opcion("b", "B")), List.of(new Opcion("x", "X"), new Opcion("y", "Y")), correctas, false);
    }
    @ParameterizedTest @EnumSource(value=Tipo.class, names={"OPCION_UNICA","SELECCION_MULTIPLE","VERDADERO_FALSO","IMAGEN","RELACIONAR"})
    void laSeleccionSeCalificaSoloConLaClaveDelServidor(Tipo tipo) {
        Pregunta p = pregunta(tipo, List.of("a"));
        assertEquals(new BigDecimal("2.50"), grading.corregir(List.of(p), Map.of("q", List.of("a"))).puntos().get("q"));
        assertEquals(BigDecimal.ZERO, grading.corregir(List.of(p), Map.of("q", List.of("b"))).puntos().get("q"));
    }
    @Test void seleccionMultipleExigeElConjuntoCompletoSinParcialesInventados() {
        var p = pregunta(Tipo.SELECCION_MULTIPLE, List.of("a","b"));
        assertEquals(BigDecimal.ZERO, grading.corregir(List.of(p), Map.of("q",List.of("a"))).puntos().get("q"));
        assertEquals(p.puntos(), grading.corregir(List.of(p), Map.of("q",List.of("b","a"))).puntos().get("q"));
    }
    @Test void ordenYEspaciosMantienenLaSecuencia() {
        for (Tipo tipo : List.of(Tipo.ORDENAR, Tipo.COMPLETAR)) {
            var p = pregunta(tipo, List.of("a","b"));
            assertEquals(BigDecimal.ZERO, grading.corregir(List.of(p), Map.of("q",List.of("b","a"))).puntos().get("q"));
            assertEquals(p.puntos(), grading.corregir(List.of(p), Map.of("q",List.of("a","b"))).puntos().get("q"));
        }
    }
    @Test void respuestaCortaNormalizaUnicodeYMayusculasSegunConfiguracion() {
        var p = pregunta(Tipo.RESPUESTA_CORTA, List.of("café"));
        assertEquals(p.puntos(), grading.corregir(List.of(p), Map.of("q",List.of(" CAFE\u0301 "))).puntos().get("q"));
    }
    @ParameterizedTest @EnumSource(value=Tipo.class,names={"RESPUESTA_LARGA","ARCHIVO"})
    void respuestaHumanaNoSeConvierteEnNotaDefinitiva(Tipo tipo) {
        var p = pregunta(tipo, List.of());
        var result = grading.corregir(List.of(p), Map.of("q",List.of("evidencia")));
        assertEquals(List.of("q"), result.pendientes()); assertFalse(result.puntos().containsKey("q"));
    }
    @Test void escalaYPuntajesNoCambianLaReglaAcademicaExistente() {
        assertEquals(new BigDecimal("1"), grading.nota(BigDecimal.ZERO, BigDecimal.TEN));
        assertEquals(new BigDecimal("8.75"), grading.nota(new BigDecimal("7"), new BigDecimal("8")));
        assertEquals(new BigDecimal("10.00"), grading.nota(BigDecimal.TEN, BigDecimal.TEN));
    }
    @Test void noPublicaClavesConOpcionesInexistentesNiIdsDuplicados() {
        assertThrows(IllegalArgumentException.class, () -> grading.validar(List.of(pregunta(Tipo.OPCION_UNICA,List.of("ajena"))),true));
        var p = pregunta(Tipo.OPCION_UNICA,List.of("a"));
        assertThrows(IllegalArgumentException.class, () -> grading.validar(List.of(p,p),true));
        assertThrows(IllegalArgumentException.class, () -> grading.validar(List.of(),true));
    }
    @Test void formulaEsComparacionExactaNoEvaluacionDeCodigo() {
        var p = pregunta(Tipo.FORMULA,List.of("2*x"));
        assertEquals(BigDecimal.ZERO,grading.corregir(List.of(p),Map.of("q",List.of("Runtime.exec(...)"))).puntos().get("q"));
    }
}
