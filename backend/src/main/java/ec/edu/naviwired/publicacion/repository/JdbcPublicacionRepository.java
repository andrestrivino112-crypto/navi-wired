package ec.edu.naviwired.publicacion.repository;

import ec.edu.naviwired.publicacion.model.Publicacion;
import ec.edu.naviwired.cliente.repository.AccesoDatosException;
import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;
import java.util.*;

@Repository
public class JdbcPublicacionRepository implements PublicacionRepository {
    private static final String SELECT="""
        SELECT p.*,u.alias,i.version AS avatar_version,r.likes,r.dislikes,propia.tipo AS mi_reaccion
        FROM publicacion p JOIN usuario u ON u.id=p.usuario_id
        LEFT JOIN perfil_imagen i ON i.usuario_id=u.id AND i.tipo='avatar'
        LEFT JOIN LATERAL (
            SELECT count(*) FILTER (WHERE tipo='like') AS likes,
                   count(*) FILTER (WHERE tipo='dislike') AS dislikes
            FROM publicacion_reaccion WHERE publicacion_id=p.id
        ) r ON true
        LEFT JOIN publicacion_reaccion propia ON propia.publicacion_id=p.id AND propia.usuario_id=?
        """;
    private final DataSource ds;
    public JdbcPublicacionRepository(DataSource ds) { this.ds=ds; }
    public List<Publicacion> recientes(Long lector) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement(SELECT+" ORDER BY p.id DESC LIMIT 50")) {
            ps.setLong(1,lector);
            try(ResultSet rs=ps.executeQuery()) {
                List<Publicacion> lista=new ArrayList<>(); while(rs.next()) lista.add(mapear(rs)); return lista;
            }
        } catch(SQLException e) { throw fallo(e); }
    }
    public Optional<Publicacion> findById(Long id,Long lector) {
        try(Connection c=ds.getConnection()) {
            return obtener(c,id,lector);
        } catch(SQLException e) { throw fallo(e); }
    }
    public Long crear(Long usuarioId,String contenido) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement("INSERT INTO publicacion(usuario_id,contenido) VALUES(?,?) RETURNING id")) {
            ps.setLong(1,usuarioId);ps.setString(2,contenido);
            try(ResultSet rs=ps.executeQuery()) {
                rs.next();return rs.getLong("id");
            }
        } catch(SQLException e) { throw fallo(e); }
    }
    public Optional<Publicacion> reaccionar(Long id,Long usuario,String tipo) {
        try(Connection c=ds.getConnection()) {
            c.setAutoCommit(false);
            try {
                // Evita que un borrado concurrente invalide la FK durante el voto.
                try(PreparedStatement lock=c.prepareStatement("SELECT id FROM publicacion WHERE id=? FOR KEY SHARE")) {
                    lock.setLong(1,id);
                    try(ResultSet rs=lock.executeQuery()) {
                        if(!rs.next()) { c.rollback();return Optional.empty(); }
                    }
                }
                String sql=tipo==null
                    ?"DELETE FROM publicacion_reaccion WHERE publicacion_id=? AND usuario_id=?"
                    :"""
                        INSERT INTO publicacion_reaccion(publicacion_id,usuario_id,tipo) VALUES(?,?,?)
                        ON CONFLICT(publicacion_id,usuario_id) DO UPDATE
                        SET tipo=EXCLUDED.tipo,actualizado_en=CURRENT_TIMESTAMP
                        """;
                try(PreparedStatement ps=c.prepareStatement(sql)) {
                    ps.setLong(1,id);ps.setLong(2,usuario);
                    if(tipo!=null) ps.setString(3,tipo);
                    ps.executeUpdate();
                }
                Optional<Publicacion> resultado=obtener(c,id,usuario);
                c.commit();
                return resultado;
            } catch(SQLException | RuntimeException e) {
                c.rollback();throw e;
            }
        } catch(SQLException e) { throw fallo(e); }
    }
    private Optional<Publicacion> obtener(Connection c,Long id,Long lector) throws SQLException {
        try(PreparedStatement ps=c.prepareStatement(SELECT+" WHERE p.id=?")) {
            ps.setLong(1,lector);ps.setLong(2,id);
            try(ResultSet rs=ps.executeQuery()) { return rs.next()?Optional.of(mapear(rs)):Optional.empty(); }
        }
    }
    public boolean actualizar(Long id,Long autor,String contenido) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement("UPDATE publicacion SET contenido=?,editado_en=CURRENT_TIMESTAMP WHERE id=? AND usuario_id=?")) {
            ps.setString(1,contenido);ps.setLong(2,id);ps.setLong(3,autor);return ps.executeUpdate()==1;
        } catch(SQLException e) { throw fallo(e); }
    }
    public boolean eliminar(Long id,Long autor) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement("DELETE FROM publicacion WHERE id=? AND usuario_id=?")) {
            ps.setLong(1,id);ps.setLong(2,autor);return ps.executeUpdate()==1;
        } catch(SQLException e) { throw fallo(e); }
    }
    private Publicacion mapear(ResultSet r) throws SQLException {
        Timestamp editado=r.getTimestamp("editado_en");
        return new Publicacion(r.getLong("id"),r.getLong("usuario_id"),r.getString("alias"),r.getString("contenido"),r.getTimestamp("creado_en").toInstant().toString(),editado==null?null:editado.toInstant().toString(),r.getObject("avatar_version")==null?null:"/api/perfiles/"+r.getLong("usuario_id")+"/avatar?v="+r.getString("avatar_version"),r.getLong("likes"),r.getLong("dislikes"),r.getString("mi_reaccion"));
    }
    private AccesoDatosException fallo(SQLException e) { return new AccesoDatosException("Falló una operación del muro",e); }
}
