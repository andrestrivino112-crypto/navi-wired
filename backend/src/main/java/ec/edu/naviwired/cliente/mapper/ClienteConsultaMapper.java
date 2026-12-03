package ec.edu.naviwired.cliente.mapper;
import ec.edu.naviwired.cliente.dto.request.ClienteConsultaRequest;
import ec.edu.naviwired.cliente.model.Cliente;
import org.apache.ibatis.annotations.*;
import java.util.List;
@Mapper
public interface ClienteConsultaMapper {
    List<Cliente> listar(@Param("consulta") ClienteConsultaRequest consulta);
    long contar(@Param("consulta") ClienteConsultaRequest consulta);
}
