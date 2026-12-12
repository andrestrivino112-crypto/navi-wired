package ec.edu.naviwired.cliente.service;

import ec.edu.naviwired.cliente.exception.ClienteDuplicadoException;
import ec.edu.naviwired.cliente.exception.ClienteNoEncontradoException;
import ec.edu.naviwired.cliente.exception.LoteInvalidoException;
import ec.edu.naviwired.cliente.exception.OrigenDesconocidoException;

import ec.edu.naviwired.cliente.dto.request.BusquedaExternaRequest;
import ec.edu.naviwired.cliente.dto.request.ClienteRequest;
import ec.edu.naviwired.cliente.dto.request.LoteExternoRequest;
import ec.edu.naviwired.cliente.dto.response.LoteResponse;
import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.model.Origen;
import java.util.List;

/**
 * Lo que la presentación puede pedirle al negocio de clientes. Lo usan los dos caminos de entrada: el Servlet
 * (CRUD del front principal) y el endpoint SOAP (sistema externo). No saben nada de SQL y este contrato no sabe nada de HTTP ni de XML.
 */
public interface ClienteService {
    // ── CRUD del front principal ────────────────────────────────────────────────────────────────────
    /** Los primeros {@value ClienteServiceImpl#MAX_LISTADO} clientes; el listado completo se pide paginado. */
    List<Cliente> listarClientes();
    long contarClientes();
    /** @throws ClienteNoEncontradoException si el id no existe */
    Cliente obtenerCliente(Long id);
    /** Crea un cliente con origen NAVI. @throws ec.edu.naviwired.shared.exception.ValidacionException datos inválidos; @throws ClienteDuplicadoException correo repetido */
    Cliente registrarCliente(ClienteRequest datos);
    Cliente actualizarCliente(Long id, ClienteRequest datos);
    void eliminarCliente(Long id);
    /** El catálogo que se usa para mostrar y filtrar el origen de cada cliente. */
    List<Origen> listarOrigenes();

    // ── Sistema externo (SOAP) ──────────────────────────────────────────────────────────────────────
    /**
     * Registra de 1 a 2000 clientes de un origen externo, todos con las mismas reglas que el CRUD.
     * @throws LoteInvalidoException lote vacío o grande, origen en blanco, o algún registro inválido (no se guarda ninguno)
     * @throws OrigenDesconocidoException origen inexistente, inactivo o no externo
     */
    LoteResponse registrarLote(LoteExternoRequest lote);
    /** @throws LoteInvalidoException origen en blanco; @throws OrigenDesconocidoException origen inexistente, inactivo o no externo */
    ConsultaExterna consultarExterno(BusquedaExternaRequest busqueda);
}
