package ec.edu.naviwired.cliente.service;

import ec.edu.naviwired.cliente.exception.ClienteDuplicadoException;
import ec.edu.naviwired.cliente.exception.ClienteNoEncontradoException;
import ec.edu.naviwired.cliente.exception.LoteInvalidoException;
import ec.edu.naviwired.cliente.exception.OrigenDesconocidoException;

import ec.edu.naviwired.cliente.dto.request.BusquedaExternaRequest;
import ec.edu.naviwired.cliente.dto.request.ClienteRequest;
import ec.edu.naviwired.cliente.dto.request.LoteExternoRequest;
import ec.edu.naviwired.cliente.dto.response.LoteResponse;
import ec.edu.naviwired.cliente.dto.response.Rechazo;
import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.model.Origen;
import ec.edu.naviwired.cliente.repository.ClienteExternoRepository;
import ec.edu.naviwired.cliente.repository.ClienteRepository;
import ec.edu.naviwired.cliente.repository.OrigenRepository;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Orquesta el CRUD y el lote. Cada paso lo hace un colaborador que llega por interfaz (inyección por constructor). */
@Service
public class ClienteServiceImpl implements ClienteService {
    public static final int MAX_LISTADO = 1000, MAX_LOTE = 2000, MAX_RESULTADOS = 20;
    public static final String ORIGEN_INTERNO = "NAVI";
    private final ClienteRepository clientes;
    private final ClienteExternoRepository externos;
    private final OrigenRepository origenes;
    private final ValidadorCliente validador;
    private final ClasificadorLote clasificador;

    public ClienteServiceImpl(ClienteRepository clientes, ClienteExternoRepository externos, OrigenRepository origenes,
                              ValidadorCliente validador, ClasificadorLote clasificador) {
        this.clientes = clientes; this.externos = externos; this.origenes = origenes; this.validador = validador; this.clasificador = clasificador;
    }

    // ── CRUD ────────────────────────────────────────────────────────────────────────────────────────
    @Override public List<Cliente> listarClientes() { return clientes.findAll(MAX_LISTADO); }
    @Override public long contarClientes() { return clientes.count(); }
    @Override public Cliente obtenerCliente(Long id) { return clientes.findById(id).orElseThrow(() -> noExiste(id)); }

    @Override public Cliente registrarCliente(ClienteRequest datos) {
        ClienteRequest d = validador.validar(datos, null);
        if (clientes.existsByCorreo(d.correo())) throw new ClienteDuplicadoException("Ya existe un cliente con ese correo");
        return clientes.save(Cliente.nuevo(d.nombre(), d.apellido(), d.correo(), d.telefono(), ORIGEN_INTERNO, null));
    }

    @Override public Cliente actualizarCliente(Long id, ClienteRequest datos) {
        Cliente anterior = obtenerCliente(id);
        ClienteRequest d = validador.validar(datos, anterior.telefono());
        if (clientes.existsByCorreoAndIdNot(d.correo(), id)) throw new ClienteDuplicadoException("Ya existe otro cliente con ese correo");
        if (!clientes.update(new Cliente(id, d.nombre(), d.apellido(), d.correo(), d.telefono(), anterior.origen(), anterior.origenNombre(), anterior.codigoExterno())))
            throw noExiste(id);
        return obtenerCliente(id);
    }

    @Override public void eliminarCliente(Long id) { if (!clientes.deleteById(id)) throw noExiste(id); }
    @Override public List<Origen> listarOrigenes() { return origenes.listar(); }
    private ClienteNoEncontradoException noExiste(Long id) { return new ClienteNoEncontradoException("No existe un cliente con id " + id); }

    // ── Sistema externo ─────────────────────────────────────────────────────────────────────────────
    @Override public LoteResponse registrarLote(LoteExternoRequest lote) {
        var lista = lote == null ? null : lote.registros();
        if (lista == null || lista.isEmpty()) throw new LoteInvalidoException("Envíe entre 1 y " + MAX_LOTE + " registros por lote");
        if (lista.size() > MAX_LOTE) throw new LoteInvalidoException("Un lote admite como máximo " + MAX_LOTE + " registros");
        String origen = origenExterno(lote.origen());
        LoteClasificado revisado = clasificador.clasificar(lista);
        if (revisado.invalidos() > 0) throw new LoteInvalidoException(explicar(revisado));

        List<Cliente> nuevos = revisado.validos().stream().map(v -> Cliente.nuevo(v.datos().datos().nombre(), v.datos().datos().apellido(),
                v.datos().datos().correo(), v.datos().datos().telefono(), origen, v.datos().codigoExterno())).toList();
        Set<String> insertados = externos.insertarLote(origen, nuevos);
        var omitidos = revisado.validos().stream().filter(v -> !insertados.contains(v.datos().codigoExterno())).toList();
        Set<String> yaEstaban = omitidos.isEmpty() ? Set.of()
                : externos.codigosExistentes(origen, omitidos.stream().map(v -> v.datos().codigoExterno()).collect(Collectors.toSet()));
        int duplicados = revisado.repetidos(), rechazados = 0;
        List<Rechazo> rechazos = new ArrayList<>();
        for (var v : omitidos) {
            String codigo = v.datos().codigoExterno();
            if (yaEstaban.contains(codigo)) { duplicados++; continue; }
            rechazados++;
            if (rechazos.size() < ClasificadorLote.MAX_DETALLE) rechazos.add(new Rechazo(v.posicion(), codigo, "El correo ya pertenece a otro cliente"));
        }
        return new LoteResponse(lista.size(), insertados.size(), duplicados, rechazados, rechazos);
    }

    @Override public ConsultaExterna consultarExterno(BusquedaExternaRequest busqueda) {
        String origen = origenExterno(busqueda == null ? null : busqueda.origen());
        long total = externos.contarPorOrigen(origen);
        String codigo = vacioANulo(busqueda.codigoExterno()), correo = vacioANulo(busqueda.correo());
        if (correo != null) correo = correo.toLowerCase(Locale.ROOT);
        if (codigo == null && correo == null) return new ConsultaExterna(total, List.of());
        return new ConsultaExterna(total, externos.buscar(origen, codigo, correo, MAX_RESULTADOS));
    }

    private String origenExterno(String codigo) {
        if (codigo == null || codigo.isBlank()) throw new LoteInvalidoException("El sistema es obligatorio");
        String limpio = codigo.strip();
        return origenes.externoActivo(limpio).map(Origen::codigo)
                .orElseThrow(() -> new OrigenDesconocidoException("El sistema «" + limpio + "» no existe, está inactivo o no es externo"));
    }

    private static String explicar(LoteClasificado revisado) {
        var texto = new StringBuilder("El lote tiene ").append(revisado.invalidos()).append(revisado.invalidos() == 1 ? " registro inválido" : " registros inválidos")
                .append(" y no se guardó ninguno.");
        for (Rechazo r : revisado.detalle())
            texto.append(" #").append(r.posicion()).append(r.codigoExterno() == null ? "" : " (" + r.codigoExterno() + ")").append(": ").append(r.motivo()).append('.');
        if (revisado.invalidos() > revisado.detalle().size()) texto.append(" Y ").append(revisado.invalidos() - revisado.detalle().size()).append(" más.");
        return texto.toString();
    }

    private static String vacioANulo(String valor) { return valor == null || valor.isBlank() ? null : valor.strip(); }
}
