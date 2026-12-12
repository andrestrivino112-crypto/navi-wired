package ec.edu.naviwired.cliente.repository;

import ec.edu.naviwired.cliente.model.Cliente;
import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;
import java.util.*;
import java.util.function.Function;

@Repository
public class JdbcClienteExternoRepository implements ClienteExternoRepository {
    /** Una sola sentencia por lote: PostgreSQL expande los arreglos y omite lo que choca con un UNIQUE; RETURNING dice qué entró. */
    private static final String INSERTAR = """
            INSERT INTO cliente(nombre,apellido,correo,telefono,origen_id,codigo_externo)
            SELECT t.n, t.a, t.m, t.t, o.id, t.c
            FROM unnest(?::text[],?::text[],?::text[],?::text[],?::text[]) AS t(c,n,a,m,t)
            CROSS JOIN (SELECT id FROM origen WHERE codigo = ?) o
            ON CONFLICT DO NOTHING
            RETURNING codigo_externo""";
    private final DataSource dataSource;
    public JdbcClienteExternoRepository(DataSource dataSource) { this.dataSource = dataSource; }

    @Override public Set<String> insertarLote(String origen, List<Cliente> clientes) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(INSERTAR)) {
            ps.setArray(1, columna(c, clientes, Cliente::codigoExterno));
            ps.setArray(2, columna(c, clientes, Cliente::nombre));
            ps.setArray(3, columna(c, clientes, Cliente::apellido));
            ps.setArray(4, columna(c, clientes, Cliente::correo));
            ps.setArray(5, columna(c, clientes, Cliente::telefono));
            ps.setString(6, origen);
            try (ResultSet rs = ps.executeQuery()) {
                Set<String> insertados = new HashSet<>(clientes.size() * 2);
                while (rs.next()) insertados.add(rs.getString(1));
                return insertados;
            }
        } catch (SQLException e) { throw fallo(e); }
    }

    @Override public Set<String> codigosExistentes(String origen, Collection<String> codigos) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT c.codigo_externo FROM cliente c WHERE c.origen_id = (SELECT id FROM origen WHERE codigo = ?) AND c.codigo_externo = ANY(?)")) {
            ps.setString(1, origen);
            ps.setArray(2, c.createArrayOf("text", codigos.toArray(String[]::new)));
            try (ResultSet rs = ps.executeQuery()) {
                Set<String> existentes = new HashSet<>();
                while (rs.next()) existentes.add(rs.getString(1));
                return existentes;
            }
        } catch (SQLException e) { throw fallo(e); }
    }

    @Override public long contarPorOrigen(String origen) {
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement("SELECT count(*) FROM cliente WHERE origen_id = (SELECT id FROM origen WHERE codigo = ?)")) {
            ps.setString(1, origen);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getLong(1); }
        } catch (SQLException e) { throw fallo(e); }
    }

    @Override public List<Cliente> buscar(String origen, String codigoExterno, String correo, int limite) {
        if (codigoExterno == null && correo == null) return List.of();
        var sql = new StringBuilder(ClienteSql.SELECT).append(" WHERE true");
        if (codigoExterno != null) sql.append(" AND o.codigo = ? AND c.codigo_externo = ?");
        if (correo != null) sql.append(" AND c.correo = ?");
        sql.append(" ORDER BY c.id LIMIT ?");
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(sql.toString())) {
            int i = 1;
            if (codigoExterno != null) { ps.setString(i++, origen); ps.setString(i++, codigoExterno); }
            if (correo != null) ps.setString(i++, correo);
            ps.setInt(i, limite);
            try (ResultSet rs = ps.executeQuery()) {
                List<Cliente> lista = new ArrayList<>();
                while (rs.next()) lista.add(ClienteSql.mapear(rs));
                return lista;
            }
        } catch (SQLException e) { throw fallo(e); }
    }

    private static java.sql.Array columna(Connection c, List<Cliente> clientes, Function<Cliente, String> campo) throws SQLException {
        return c.createArrayOf("text", clientes.stream().map(campo).toArray(String[]::new));
    }

    private static RuntimeException fallo(SQLException e) { return new AccesoDatosException("Falló una operación de clientes externos", e); }
}
