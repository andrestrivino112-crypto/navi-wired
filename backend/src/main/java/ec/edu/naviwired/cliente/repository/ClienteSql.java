package ec.edu.naviwired.cliente.repository;

import ec.edu.naviwired.cliente.model.Cliente;
import java.sql.ResultSet;
import java.sql.SQLException;

/** La consulta base y el mapeo de fila que comparten los repositorios JDBC de clientes. */
final class ClienteSql {
    private ClienteSql() {}
    static final String SELECT = "SELECT c.id,c.nombre,c.apellido,c.correo,c.telefono,o.codigo AS origen,o.nombre AS origen_nombre,c.codigo_externo "
            + "FROM cliente c JOIN origen o ON o.id = c.origen_id";

    static Cliente mapear(ResultSet rs) throws SQLException {
        return new Cliente(rs.getLong("id"), rs.getString("nombre"), rs.getString("apellido"), rs.getString("correo"), rs.getString("telefono"),
                rs.getString("origen"), rs.getString("origen_nombre"), rs.getString("codigo_externo"));
    }
}
