package ec.edu.naviwired.cliente.repository;

import ec.edu.naviwired.cliente.model.Origen;
import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcOrigenRepository implements OrigenRepository {
    private static final String SELECT = "SELECT id,codigo,nombre,tipo,activo FROM origen";
    private final DataSource dataSource;
    public JdbcOrigenRepository(DataSource dataSource) { this.dataSource = dataSource; }

    @Override public List<Origen> listar() {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(SELECT + " ORDER BY id"); ResultSet rs = ps.executeQuery()) {
            List<Origen> lista = new ArrayList<>();
            while (rs.next()) lista.add(mapear(rs));
            return lista;
        } catch (SQLException e) { throw fallo(e); }
    }

    @Override public Optional<Origen> externoActivo(String codigo) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(SELECT + " WHERE codigo = ? AND tipo = 'externo' AND activo")) {
            ps.setString(1, codigo);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? Optional.of(mapear(rs)) : Optional.empty(); }
        } catch (SQLException e) { throw fallo(e); }
    }

    private static Origen mapear(ResultSet rs) throws SQLException {
        return new Origen(rs.getLong("id"), rs.getString("codigo"), rs.getString("nombre"), rs.getString("tipo"), rs.getBoolean("activo"));
    }

    private static RuntimeException fallo(SQLException e) { return new AccesoDatosException("Falló la consulta de orígenes", e); }
}
