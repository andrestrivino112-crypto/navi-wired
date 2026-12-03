package ec.edu.naviwired.publicacion.mapper;
import ec.edu.naviwired.publicacion.dto.request.PublicacionConsultaRequest;
import ec.edu.naviwired.publicacion.model.Publicacion;
import org.apache.ibatis.annotations.*;
import java.util.List;
@Mapper
public interface PublicacionConsultaMapper {
    List<Publicacion> listar(@Param("lector") Long lector,@Param("consulta") PublicacionConsultaRequest consulta);
    long contar(@Param("lector") Long lector,@Param("consulta") PublicacionConsultaRequest consulta);
}
