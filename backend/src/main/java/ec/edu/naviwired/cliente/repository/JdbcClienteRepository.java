package ec.edu.naviwired.cliente.repository;

import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.exception.ClienteDuplicadoException;
import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;
import java.util.*;

@Repository
public class JdbcClienteRepository implements ClienteRepository {
    /** Una sola sentencia: inserta (el origen se resuelve por su código) y devuelve la fila ya unida con el origen. */
    private static final String INSERTAR = "WITH n AS (INSERT INTO cliente(nombre,apellido,correo,telefono,origen_id,codigo_externo) "
            + "VALUES(?,?,?,?,(SELECT id FROM origen WHERE codigo = ?),?) RETURNING *) "
            + "SELECT n.id,n.nombre,n.apellido,n.correo,n.telefono,o.codigo AS origen,o.nombre AS origen_nombre,n.codigo_externo FROM n JOIN origen o ON o.id = n.origen_id";
    private final DataSource dataSource;
    public JdbcClienteRepository(DataSource dataSource) { this.dataSource = dataSource; }
    public List<Cliente> findAll(int limite) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(ClienteSql.SELECT + " ORDER BY c.id LIMIT ?")) {
            ps.setInt(1, limite);
            try (ResultSet rs = ps.executeQuery()) {
                List<Cliente> lista = new ArrayList<>();
                while (rs.next()) lista.add(ClienteSql.mapear(rs));
                return lista;
            }
        } catch (SQLException e) { throw fallo(e); }
    }
    public long count() {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement("SELECT count(*) FROM cliente"); ResultSet rs = ps.executeQuery()) {
            rs.next(); return rs.getLong(1);
        } catch (SQLException e) { throw fallo(e); }
    }
    public Optional<Cliente> findById(Long id) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(ClienteSql.SELECT + " WHERE c.id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? Optional.of(ClienteSql.mapear(rs)) : Optional.empty(); }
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
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(INSERTAR)) {
            ps.setString(1, cliente.nombre()); ps.setString(2, cliente.apellido()); ps.setString(3, cliente.correo()); ps.setString(4, cliente.telefono());
            ps.setString(5, cliente.origen()); ps.setString(6, cliente.codigoExterno());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("INSERT sin fila");
                return ClienteSql.mapear(rs);
            }
        } catch (SQLException e) { throw fallo(e); }
    }
    public boolean update(Cliente cliente) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement("UPDATE cliente SET nombre=?,apellido=?,correo=?,telefono=? WHERE id = ?")) {
            ps.setString(1, cliente.nombre()); ps.setString(2, cliente.apellido()); ps.setString(3, cliente.correo()); ps.setString(4, cliente.telefono());
            ps.setLong(5, cliente.id()); return ps.executeUpdate() == 1;
        } catch (SQLException e) { throw fallo(e); }
    }
    public boolean deleteById(Long id) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM cliente WHERE id = ?")) {
            ps.setLong(1, id); return ps.executeUpdate() == 1;
        } catch (SQLException e) { throw fallo(e); }
    }
    private RuntimeException fallo(SQLException e) {
        // La restricción UNIQUE también cubre dos peticiones concurrentes.
        if ("23505".equals(e.getSQLState())) return new ClienteDuplicadoException("Ya existe un cliente con ese correo");
        return new AccesoDatosException("Falló una operación de clientes", e);
    }
}
