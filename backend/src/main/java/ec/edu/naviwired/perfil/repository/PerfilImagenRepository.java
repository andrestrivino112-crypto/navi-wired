package ec.edu.naviwired.perfil.repository;

import ec.edu.naviwired.cliente.repository.AccesoDatosException;
import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;
import java.util.*;

@Repository
public class PerfilImagenRepository {
    private final DataSource ds;
    public PerfilImagenRepository(DataSource ds) { this.ds=ds; }
    public Map<String,String> urls(Long usuario) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement("SELECT tipo,version FROM perfil_imagen WHERE usuario_id=?")) {
            ps.setLong(1,usuario);
            try(ResultSet rs=ps.executeQuery()) {
                Map<String,String> urls=new HashMap<>();
                while(rs.next()) urls.put(rs.getString(1),"/api/perfiles/"+usuario+"/"+rs.getString(1)+"?v="+rs.getString(2));
                return urls;
            }
        } catch(SQLException e) { throw fallo(e); }
    }
    public Optional<byte[]> obtener(Long usuario,String tipo) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement("SELECT contenido FROM perfil_imagen WHERE usuario_id=? AND tipo=?")) {
            ps.setLong(1,usuario);ps.setString(2,tipo);
            try(ResultSet rs=ps.executeQuery()) { return rs.next()?Optional.of(rs.getBytes(1)):Optional.empty(); }
        } catch(SQLException e) { throw fallo(e); }
    }
    public void guardar(Long usuario,String tipo,byte[] contenido) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement("INSERT INTO perfil_imagen(usuario_id,tipo,contenido,version) VALUES(?,?,?,?) ON CONFLICT(usuario_id,tipo) DO UPDATE SET contenido=EXCLUDED.contenido,version=EXCLUDED.version")) {
            ps.setLong(1,usuario);ps.setString(2,tipo);ps.setBytes(3,contenido);ps.setObject(4,UUID.randomUUID());ps.executeUpdate();
        } catch(SQLException e) { throw fallo(e); }
    }
    public void eliminar(Long usuario,String tipo) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement("DELETE FROM perfil_imagen WHERE usuario_id=? AND tipo=?")) {
            ps.setLong(1,usuario);ps.setString(2,tipo);ps.executeUpdate();
        } catch(SQLException e) { throw fallo(e); }
    }
    private AccesoDatosException fallo(SQLException e) { return new AccesoDatosException("No se pudo guardar o consultar la imagen del perfil",e); }
}
