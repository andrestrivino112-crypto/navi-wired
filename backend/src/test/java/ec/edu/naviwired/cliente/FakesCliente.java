package ec.edu.naviwired.cliente;

import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.model.Origen;
import ec.edu.naviwired.cliente.repository.ClienteExternoRepository;
import ec.edu.naviwired.cliente.repository.ClienteRepository;
import ec.edu.naviwired.cliente.repository.OrigenRepository;
import ec.edu.naviwired.cliente.service.*;
import jakarta.validation.Validation;
import java.util.*;

/** Repositorios en memoria que respetan los UNIQUE como PostgreSQL, para probar el servicio real sin base de datos. */
public final class FakesCliente {
    private FakesCliente() {}

    public static class RepoFalso implements ClienteRepository, ClienteExternoRepository {
        public final Map<Long, Cliente> filas = new LinkedHashMap<>();
        long siguiente = 1;
        public int ultimoLimite, busquedas;
        public String ultimoCorreoBuscado;
        boolean choca(Cliente c, Long salvo) {
            return filas.values().stream().anyMatch(f -> !f.id().equals(salvo) && (f.correo().equals(c.correo())
                    || (c.codigoExterno() != null && c.codigoExterno().equals(f.codigoExterno()) && c.origen().equals(f.origen()))));
        }
        public List<Cliente> findAll(int limite) { ultimoLimite = limite; return filas.values().stream().limit(limite).toList(); }
        public long count() { return filas.size(); }
        public Optional<Cliente> findById(Long id) { return Optional.ofNullable(filas.get(id)); }
        public boolean existsByCorreo(String correo) { return filas.values().stream().anyMatch(f -> f.correo().equals(correo)); }
        public boolean existsByCorreoAndIdNot(String correo, Long id) { return filas.values().stream().anyMatch(f -> f.correo().equals(correo) && !f.id().equals(id)); }
        public Cliente save(Cliente c) {
            var g = new Cliente(siguiente++, c.nombre(), c.apellido(), c.correo(), c.telefono(), c.origen(), c.origen(), c.codigoExterno());
            filas.put(g.id(), g); return g;
        }
        public boolean update(Cliente c) {
            var anterior = filas.get(c.id());
            if (anterior == null) return false;
            filas.put(c.id(), new Cliente(c.id(), c.nombre(), c.apellido(), c.correo(), c.telefono(), anterior.origen(), anterior.origenNombre(), anterior.codigoExterno()));
            return true;
        }
        public boolean deleteById(Long id) { return filas.remove(id) != null; }
        public Set<String> insertarLote(String origen, List<Cliente> clientes) {
            Set<String> nuevos = new LinkedHashSet<>();
            for (var c : clientes) if (!choca(c, null)) { save(c); nuevos.add(c.codigoExterno()); }
            return nuevos;
        }
        public Set<String> codigosExistentes(String origen, Collection<String> codigos) {
            var r = new HashSet<String>();
            for (var f : filas.values()) if (origen.equals(f.origen()) && codigos.contains(f.codigoExterno())) r.add(f.codigoExterno());
            return r;
        }
        public long contarPorOrigen(String origen) { return filas.values().stream().filter(f -> f.origen().equals(origen)).count(); }
        public List<Cliente> buscar(String origen, String codigo, String correo, int limite) {
            busquedas++; ultimoCorreoBuscado = correo;
            return filas.values().stream().filter(f -> (codigo == null || (f.origen().equals(origen) && codigo.equals(f.codigoExterno()))) && (correo == null || f.correo().equals(correo))).limit(limite).toList();
        }
    }

    public static final Origen NAVI = new Origen(1L, "NAVI", "NAVI WIRED", "interno", true), FACT = new Origen(2L, "SIM-FACT", "Facturación", "externo", true);
    public static final OrigenRepository ORIGENES = new OrigenRepository() {
        public List<Origen> listar() { return List.of(NAVI, FACT); }
        public Optional<Origen> externoActivo(String codigo) { return FACT.codigo().equals(codigo) ? Optional.of(FACT) : Optional.empty(); }
    };


    /** El servicio real con sus colaboradores reales (validador y clasificador); solo el acceso a datos es falso. */
    public static ClienteService servicioSobre(RepoFalso repo) {
        ValidadorCliente validador = new ValidadorClienteImpl(Validation.buildDefaultValidatorFactory().getValidator());
        return new ClienteServiceImpl(repo, repo, ORIGENES, validador, new ClasificadorLote(validador));
    }
}
