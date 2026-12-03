package ec.edu.naviwired.chat.repository;
import ec.edu.naviwired.chat.model.Mensaje;
import ec.edu.naviwired.chat.bot.ChatBotProvider.Respuesta;
import ec.edu.naviwired.cliente.repository.AccesoDatosException;
import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;
import java.util.*;

@Repository
public class JdbcChatRepository implements ChatRepository {
    private final DataSource ds;
    public JdbcChatRepository(DataSource ds) { this.ds=ds; }
    public List<Mensaje> historial(Long usuario,int limite) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement("SELECT * FROM chat_mensaje WHERE usuario_id=? ORDER BY id DESC LIMIT ?")) {
            ps.setLong(1,usuario);ps.setInt(2,limite);
            try(ResultSet rs=ps.executeQuery()) {
                List<Mensaje> lista=new ArrayList<>();while(rs.next()) lista.add(mapear(rs));Collections.reverse(lista);return lista;
            }
        } catch(SQLException e) { throw fallo(e); }
    }
    public Map<String,String> memoria(Long usuario) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement("SELECT clave,valor FROM chat_memoria WHERE usuario_id=? ORDER BY clave")) {
            ps.setLong(1,usuario);
            try(ResultSet rs=ps.executeQuery()) { Map<String,String> result=new LinkedHashMap<>(); while(rs.next()) result.put(rs.getString(1),rs.getString(2)); return result; }
        } catch(SQLException e) { throw fallo(e); }
    }
    public void borrar(Long usuario) {
        try(Connection c=ds.getConnection()) {
            c.setAutoCommit(false);
            try {
                for(String table:List.of("chat_mensaje","chat_memoria")) {
                    try(PreparedStatement ps=c.prepareStatement("DELETE FROM "+table+" WHERE usuario_id=?")) { ps.setLong(1,usuario);ps.executeUpdate(); }
                }
                c.commit();
            } catch(SQLException | RuntimeException e) { c.rollback();throw e; }
        } catch(SQLException e) { throw fallo(e); }
    }
    public List<Mensaje> guardarIntercambio(Long usuario,String texto,Respuesta respuesta) {
        return guardarIntercambio(usuario,texto,respuesta,Map.of());
    }
    public List<Mensaje> guardarIntercambio(Long usuario,String texto,Respuesta respuesta,Map<String,String> memoria) {
        try(Connection c=ds.getConnection()) {
            c.setAutoCommit(false);
            try {
                Mensaje enviado=insertar(c,usuario,"user",texto,"usuario","");
                Mensaje recibido=insertar(c,usuario,"assistant",respuesta.contenido(),respuesta.proveedor(),respuesta.aviso());
                try(PreparedStatement ps=c.prepareStatement("INSERT INTO chat_memoria(usuario_id,clave,valor) VALUES(?,?,?) ON CONFLICT(usuario_id,clave) DO UPDATE SET valor=EXCLUDED.valor")) {
                    for(var item:memoria.entrySet()) { ps.setLong(1,usuario);ps.setString(2,item.getKey());ps.setString(3,item.getValue());ps.addBatch(); }
                    ps.executeBatch();
                }
                c.commit();return List.of(enviado,recibido);
            } catch(SQLException | RuntimeException e) { c.rollback(); throw e; }
        } catch(SQLException e) { throw fallo(e); }
    }
    private Mensaje insertar(Connection c,Long usuario,String rol,String texto,String proveedor,String aviso) throws SQLException {
        try(PreparedStatement ps=c.prepareStatement("INSERT INTO chat_mensaje(usuario_id,rol,contenido,proveedor,aviso) VALUES(?,?,?,?,?) RETURNING *")) {
            ps.setLong(1,usuario);ps.setString(2,rol);ps.setString(3,texto);ps.setString(4,proveedor);ps.setString(5,aviso);
            try(ResultSet rs=ps.executeQuery()) { rs.next();return mapear(rs); }
        }
    }
    private Mensaje mapear(ResultSet r) throws SQLException { return new Mensaje(r.getLong("id"),r.getString("rol"),r.getString("contenido"),r.getString("proveedor"),r.getString("aviso"),r.getTimestamp("creado_en").toInstant().toString()); }
    private AccesoDatosException fallo(SQLException e) { return new AccesoDatosException("Falló una operación del chat",e); }
}
