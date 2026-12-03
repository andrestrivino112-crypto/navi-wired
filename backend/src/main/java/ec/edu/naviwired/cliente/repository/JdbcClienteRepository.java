package ec.edu.naviwired.cliente.repository;

import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.service.ClienteDuplicadoException;
import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;
import java.util.*;

@Repository
public class JdbcClienteRepository implements ClienteRepository {
    private static final String SELECT = "SELECT id,nombre,apellido,correo,telefono FROM cliente";
    private final DataSource dataSource;
    public JdbcClienteRepository(DataSource dataSource) { this.dataSource = dataSource; }
    public List<Cliente> findAll() {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(SELECT + " ORDER BY id"); ResultSet rs = ps.executeQuery()) {
            List<Cliente> lista = new ArrayList<>();
            while (rs.next()) lista.add(mapear(rs));
            return lista;
        } catch (SQLException e) { throw fallo(e); }
    }
    public Optional<Cliente> findById(Long id) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(SELECT + " WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? Optional.of(mapear(rs)) : Optional.empty(); }
        } catch (SQLException e) { throw fallo(e); }
    }
    public boolean existsByCorreo(String correo) { return existe(correo, null); }
    public boolean existsByCorreoAndIdNot(String correo, Long id) { return existe(correo, id); }
    private boolean existe(String correo, Long id) {
        String sql = id == null ? "SELECT EXISTS(SELECT 1 FROM cliente WHERE correo = ?)" : "SELECT EXISTS(SELECT 1 FROM cliente WHERE correo = ? AND id <> ?)";
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, correo);
            if (id != null) ps.setLong(2, id);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getBoolean(1); }
        } catch (SQLException e) { throw fallo(e); }
    }
    public Cliente save(Cliente cliente) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement("INSERT INTO cliente(nombre,apellido,correo,telefono) VALUES(?,?,?,?) RETURNING id")) {
            valores(ps, cliente);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("INSERT sin id");
                return new Cliente(rs.getLong(1), cliente.nombre(), cliente.apellido(), cliente.correo(), cliente.telefono());
            }
        } catch (SQLException e) { throw fallo(e); }
    }
    public boolean update(Cliente cliente) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement("UPDATE cliente SET nombre=?,apellido=?,correo=?,telefono=? WHERE id = ?")) {
            valores(ps, cliente); ps.setLong(5, cliente.id()); return ps.executeUpdate() == 1;
        } catch (SQLException e) { throw fallo(e); }
    }
    public boolean deleteById(Long id) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM cliente WHERE id = ?")) {
            ps.setLong(1, id); return ps.executeUpdate() == 1;
        } catch (SQLException e) { throw fallo(e); }
    }
    private void valores(PreparedStatement ps, Cliente v) throws SQLException {
        ps.setString(1, v.nombre()); ps.setString(2, v.apellido()); ps.setString(3, v.correo()); ps.setString(4, v.telefono());
    }
    private Cliente mapear(ResultSet rs) throws SQLException {
        return new Cliente(rs.getLong("id"), rs.getString("nombre"), rs.getString("apellido"), rs.getString("correo"), rs.getString("telefono"));
    }
    private RuntimeException fallo(SQLException e) {
        // La restricción UNIQUE también cubre dos peticiones concurrentes.
        if ("23505".equals(e.getSQLState())) return new ClienteDuplicadoException("Ya existe un cliente con ese correo");
        return new AccesoDatosException("Falló una operación de clientes", e);
    }
}
