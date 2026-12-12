package ec.edu.bellini.sagab.modules.evaluations.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public final class EvaluationDtos {
    private EvaluationDtos() {}

    public enum Tipo { OPCION_UNICA, SELECCION_MULTIPLE, VERDADERO_FALSO, RESPUESTA_CORTA,
        RESPUESTA_LARGA, COMPLETAR, RELACIONAR, ORDENAR, IMAGEN, ARCHIVO, FORMULA }

    public record Opcion(@NotBlank @Size(max=64) String id, @NotBlank @Size(max=500) String texto) {}

    /** Solo para autoría: correctas nunca se serializa en la vista activa del alumno. */
    public record Pregunta(@NotBlank @Size(max=64) String id, @NotNull Tipo tipo,
            @NotBlank @Size(max=4000) String enunciado, @Size(max=150) String seccion,
            @NotNull @DecimalMin("0.01") @DecimalMax("999.99") @Digits(integer=3,fraction=2) BigDecimal puntos,
            boolean obligatoria, @Size(max=500) String formula, Long idImagen,
            @NotNull @Size(max=30) List<@Valid Opcion> opciones,
            @NotNull @Size(max=30) List<@Valid Opcion> columnaDerecha,
            @NotNull @Size(max=30) List<@NotNull @Size(max=1000) String> correctas,
            boolean sensibleMayusculas) {}
}
