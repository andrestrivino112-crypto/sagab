package ec.edu.bellini.sagab.modules.students.repository;

import ec.edu.bellini.sagab.modules.students.dto.request.ConsultaMatriculasRequest;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResumenResponse;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface ConsultaMatriculaMapper {
    List<MatriculaResumenResponse> listar(ConsultaMatriculasRequest consulta);
    long contar(ConsultaMatriculasRequest consulta);
}
