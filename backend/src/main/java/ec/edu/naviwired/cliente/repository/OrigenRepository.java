package ec.edu.naviwired.cliente.repository;

import ec.edu.naviwired.cliente.model.Origen;
import java.util.List;
import java.util.Optional;

/** Catálogo de orígenes: NAVI y los sistemas externos autorizados a registrar clientes. */
public interface OrigenRepository {
    List<Origen> listar();
    /** El origen si existe, está activo y es de tipo «externo». */
    Optional<Origen> externoActivo(String codigo);
}
