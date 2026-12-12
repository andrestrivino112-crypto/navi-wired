package ec.edu.naviwired.cliente.repository;

import ec.edu.naviwired.cliente.model.Cliente;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/** Lo que necesita el camino SOAP: insertar muchos clientes de golpe y buscarlos por origen y código. */
public interface ClienteExternoRepository {
    /**
     * Inserta el lote en una sola sentencia atómica y devuelve los códigos externos realmente insertados:
     * lo que choca con un UNIQUE (el mismo código en el origen o un correo ya usado) se omite sin error.
     */
    Set<String> insertarLote(String origen, List<Cliente> clientes);
    /** De esos códigos, los que ya están guardados en el origen. */
    Set<String> codigosExistentes(String origen, Collection<String> codigos);
    long contarPorOrigen(String origen);
    /** Con código: ese código dentro del origen. Con correo: ese correo en todo NAVI. Con ambos, los dos criterios. Sin ninguno, lista vacía. */
    List<Cliente> buscar(String origen, String codigoExterno, String correo, int limite);
}
