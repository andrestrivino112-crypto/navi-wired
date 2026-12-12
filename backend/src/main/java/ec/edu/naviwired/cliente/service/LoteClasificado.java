package ec.edu.naviwired.cliente.service;

import ec.edu.naviwired.cliente.dto.request.ClienteExternoRequest;
import ec.edu.naviwired.cliente.dto.response.Rechazo;
import java.util.List;

/** Un lote revisado en memoria: los registros insertables (ya normalizados), los repetidos dentro del lote y los inválidos (detalle acotado). */
public record LoteClasificado(List<Valido> validos, int repetidos, int invalidos, List<Rechazo> detalle) {
    /** posicion empieza en 1 y es la que tenía el registro en el mensaje. */
    public record Valido(int posicion, ClienteExternoRequest datos) {}
}
