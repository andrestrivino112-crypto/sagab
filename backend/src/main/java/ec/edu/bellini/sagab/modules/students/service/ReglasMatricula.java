package ec.edu.bellini.sagab.modules.students.service;

import java.time.LocalDate;
import java.time.Period;

/** Reglas que comparten el alta individual, el CSV y SOAP. */
final class ReglasMatricula {
    static final int EDAD_MINIMA = 3;
    static final int EDAD_MAXIMA = 20;
    static final String MENSAJE_EDAD =
            "Edad fuera del rango permitido (" + EDAD_MINIMA + " a " + EDAD_MAXIMA + " años)";

    private ReglasMatricula() {}

    static boolean edadPermitida(LocalDate nacimiento) {
        if (nacimiento == null) return false;
        int edad = Period.between(nacimiento, LocalDate.now()).getYears();
        return edad >= EDAD_MINIMA && edad <= EDAD_MAXIMA;
    }
}
