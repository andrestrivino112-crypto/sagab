package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests.MatriculaRequest;

import java.util.List;

/**
 * Carga de gran volumen para pruebas de capacidad: registra fichas SIN cuentas de acceso
 * ni enlaces de activación. Es todo o nada. Para altas reales use {@link ImportacionMatriculas}.
 */
public interface CargaMasivaMatriculas {
    /** @return cantidad de fichas registradas */
    int cargar(List<MatriculaRequest> estudiantes);
}
