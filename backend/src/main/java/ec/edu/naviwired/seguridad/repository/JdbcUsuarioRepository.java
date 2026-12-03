package ec.edu.naviwired.seguridad.repository;

import ec.edu.naviwired.seguridad.model.Usuario;
import ec.edu.naviwired.cliente.repository.AccesoDatosException;
import ec.edu.naviwired.shared.exception.ConflictoException;
import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;
import java.util.Optional;

@Repository
public class JdbcUsuarioRepository implements UsuarioRepository {
    private final DataSource ds;
    public JdbcUsuarioRepository(DataSource ds) { this.ds = ds; }
    public Optional<Usuario> findByCorreo(String correo) { return buscar("SELECT * FROM usuario WHERE correo=?", correo); }
    public Optional<Usuario> findById(Long id) { return buscar("SELECT * FROM usuario WHERE id=?", id); }
    private Optional<Usuario> buscar(String sql, Object valor) {
        try (Connection c=ds.getConnection(); PreparedStatement ps=c.prepareStatement(sql)) {
            ps.setObject(1, valor);
            try (ResultSet rs=ps.executeQuery()) { return rs.next() ? Optional.of(mapear(rs)) : Optional.empty(); }
        } catch (SQLException e) { throw new AccesoDatosException("No se pudo consultar usuario", e); }
    }
    public Usuario crear(String alias, String correo, String hash) {
        try (Connection c=ds.getConnection(); PreparedStatement ps=c.prepareStatement("INSERT INTO usuario(alias,correo,password_hash) VALUES(?,?,?) RETURNING *")) {
            ps.setString(1,alias); ps.setString(2,correo); ps.setString(3,hash);
            try (ResultSet rs=ps.executeQuery()) { rs.next(); return mapear(rs); }
        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) throw new ConflictoException("El alias o el correo ya están registrados");
            throw new AccesoDatosException("No se pudo crear usuario", e);
        }
    }
    public boolean descripcion(Long id, String valor) { return cambiar("UPDATE usuario SET descripcion=? WHERE id=?", id, valor); }
    public boolean preferencias(Long id, String valor) { return cambiar("UPDATE usuario SET preferencias=CAST(? AS jsonb) WHERE id=?", id, valor); }
    private boolean cambiar(String sql, Long id, String valor) {
        try (Connection c=ds.getConnection(); PreparedStatement ps=c.prepareStatement(sql)) {
            ps.setString(1,valor); ps.setLong(2,id); return ps.executeUpdate()==1;
        } catch (SQLException e) { throw new AccesoDatosException("No se pudo actualizar usuario",e); }
    }
    private Usuario mapear(ResultSet r) throws SQLException {
        return new Usuario(r.getLong("id"),r.getString("alias"),r.getString("correo"),r.getString("password_hash"),r.getString("descripcion"),r.getString("preferencias"));
    }
}
