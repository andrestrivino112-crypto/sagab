package ec.edu.bellini.sagab.modules.students.dto.response;

/** Datos mínimos que se entregan a otro sistema al consultar por código. */
public record ConsultaMatriculaResponse(String codigo, String nombres, String apellidos, String nivel,
                                        String seccion, String anioLectivo, boolean activo, String origen) {}
