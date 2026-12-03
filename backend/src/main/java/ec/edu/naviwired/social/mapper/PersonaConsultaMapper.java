package ec.edu.naviwired.social.mapper;
import ec.edu.naviwired.social.dto.request.PersonaConsultaRequest;
import ec.edu.naviwired.social.model.Persona;
import org.apache.ibatis.annotations.*;
import java.util.List;
@Mapper
public interface PersonaConsultaMapper {
    List<Persona> listar(@Param("lector") Long lector,@Param("consulta") PersonaConsultaRequest consulta);
    long contar(@Param("lector") Long lector,@Param("consulta") PersonaConsultaRequest consulta);
}
