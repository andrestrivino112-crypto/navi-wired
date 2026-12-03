package ec.edu.naviwired.social.repository;

import ec.edu.naviwired.social.model.*;
import ec.edu.naviwired.cliente.repository.AccesoDatosException;
import ec.edu.naviwired.shared.exception.*;
import org.springframework.stereotype.Repository;
import javax.sql.DataSource;
import java.sql.*;
import java.util.*;

@Repository
public class SocialRepository {
    private final DataSource ds;
    public SocialRepository(DataSource ds) { this.ds=ds; }
    public List<Persona> buscar(Long yo,String texto) {
        String sql="SELECT u.id,u.alias,u.descripcion,i.version FROM usuario u LEFT JOIN perfil_imagen i ON i.usuario_id=u.id AND i.tipo='avatar' WHERE u.id<>? AND strpos(u.alias,?)>0 ORDER BY u.alias LIMIT 12";
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement(sql)) {
            ps.setLong(1,yo);ps.setString(2,texto);
            try(ResultSet r=ps.executeQuery()) { List<Persona> list=new ArrayList<>();while(r.next()) list.add(new Persona(r.getLong(1),r.getString(2),r.getString(3),avatar(r.getLong(1),r.getString(4))));return list; }
        } catch(SQLException e) { throw fallo(e); }
    }
    private static final String FRIENDS="""
        SELECT a.id,CASE WHEN a.solicitante_id=? THEN a.destinatario_id ELSE a.solicitante_id END AS otro,
          u.alias,i.version,a.estado,a.solicitante_id,a.actualizado_en,
          (SELECT count(*) FROM mensaje_directo m WHERE m.amistad_id=a.id AND m.emisor_id<>? AND m.leido_en IS NULL) AS sin_leer,
          (SELECT CASE m.tipo WHEN 'foto' THEN 'Foto' WHEN 'voz' THEN 'Nota de voz' ELSE left(m.contenido,90) END FROM mensaje_directo m WHERE m.amistad_id=a.id ORDER BY m.id DESC LIMIT 1) AS ultimo
        FROM amistad a JOIN usuario u ON u.id=CASE WHEN a.solicitante_id=? THEN a.destinatario_id ELSE a.solicitante_id END
        LEFT JOIN perfil_imagen i ON i.usuario_id=u.id AND i.tipo='avatar'
        WHERE (a.solicitante_id=? OR a.destinatario_id=?)
          AND (a.estado IN ('pendiente','aceptada') OR EXISTS(SELECT 1 FROM mensaje_directo m WHERE m.amistad_id=a.id))
        ORDER BY a.actualizado_en DESC,a.id DESC
        """;
    public List<Amistad> amistades(Long yo) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement(FRIENDS)) {
            for(int n=1;n<=5;n++) ps.setLong(n,yo);
            try(ResultSet r=ps.executeQuery()) {
                List<Amistad> list=new ArrayList<>();while(r.next()) list.add(new Amistad(r.getLong("id"),r.getLong("otro"),r.getString("alias"),avatar(r.getLong("otro"),r.getString("version")),r.getString("estado"),r.getLong("solicitante_id")==yo,r.getLong("sin_leer"),r.getString("ultimo"),instante(r,"actualizado_en")));return list;
            }
        } catch(SQLException e) { throw fallo(e); }
    }
    public Amistad solicitar(Long yo,String alias) {
        String sql="""
            INSERT INTO amistad(solicitante_id,destinatario_id)
            SELECT ?,id FROM usuario WHERE alias=? AND id<>?
            ON CONFLICT(menor_id,mayor_id) DO UPDATE SET solicitante_id=EXCLUDED.solicitante_id,destinatario_id=EXCLUDED.destinatario_id,
              estado='pendiente',actualizado_en=CURRENT_TIMESTAMP WHERE amistad.estado IN ('rechazada','eliminada') RETURNING id
            """;
        long id;
        try(Connection c=ds.getConnection();PreparedStatement exists=c.prepareStatement("SELECT id FROM usuario WHERE alias=?")) {
            exists.setString(1,alias);
            try(ResultSet r=exists.executeQuery()) {
                if(!r.next()) throw new NoEncontradoException("No existe una cuenta con ese alias");
                if(r.getLong(1)==yo) throw new IllegalArgumentException("No puedes agregarte a ti mismo");
            }
            try(PreparedStatement ps=c.prepareStatement(sql)) {
                ps.setLong(1,yo);ps.setString(2,alias);ps.setLong(3,yo);
                try(ResultSet r=ps.executeQuery()) { if(!r.next()) throw new ConflictoException("Ya existe una solicitud o una amistad con esta persona");id=r.getLong(1); }
            }
        } catch(SQLException e) { throw fallo(e); }
        return amistades(yo).stream().filter(a->a.id()==id).findFirst().orElseThrow();
    }
    private void miembro(Connection c,Long yo,Long id,boolean aceptada,boolean bloquear) throws SQLException {
        try(PreparedStatement ps=c.prepareStatement("SELECT solicitante_id,destinatario_id,estado FROM amistad WHERE id=?"+(bloquear?" FOR UPDATE":""))) {
            ps.setLong(1,id);
            try(ResultSet r=ps.executeQuery()) {
                if(!r.next()) throw new NoEncontradoException("Conversación no encontrada");
                if(r.getLong(1)!=yo && r.getLong(2)!=yo) throw new PermisoException("Esta conversación es privada");
                if(aceptada && !"aceptada".equals(r.getString(3))) throw new PermisoException("Primero deben aceptar la solicitud de amistad");
            }
        }
    }
    public void comprobar(Long yo,Long id,boolean aceptada) {
        try(Connection c=ds.getConnection()) { miembro(c,yo,id,aceptada,false); } catch(SQLException e) { throw fallo(e); }
    }
    public void responder(Long yo,Long id,String estado) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement("UPDATE amistad SET estado=?,actualizado_en=CURRENT_TIMESTAMP WHERE id=? AND destinatario_id=? AND estado='pendiente'")) {
            miembro(c,yo,id,false,false);ps.setString(1,estado);ps.setLong(2,id);ps.setLong(3,yo);
            if(ps.executeUpdate()!=1) throw new PermisoException("Solo quien recibe una solicitud pendiente puede responderla");
        } catch(SQLException e) { throw fallo(e); }
    }
    public void quitar(Long yo,Long id) {
        try(Connection c=ds.getConnection();PreparedStatement ps=c.prepareStatement("UPDATE amistad SET estado='eliminada',actualizado_en=CURRENT_TIMESTAMP WHERE id=? AND (solicitante_id=? OR destinatario_id=?)")) {
            miembro(c,yo,id,false,false);ps.setLong(1,id);ps.setLong(2,yo);ps.setLong(3,yo);ps.executeUpdate();
        } catch(SQLException e) { throw fallo(e); }
    }
    private static final String MESSAGES="SELECT m.id,m.amistad_id,m.emisor_id,u.alias,m.tipo,m.contenido,m.mime,m.duracion_ms,m.creado_en,m.editado_en,m.leido_en FROM mensaje_directo m JOIN usuario u ON u.id=m.emisor_id";
    public List<MensajeDirecto> mensajes(Long yo,Long amistad,Long antes) {
        try(Connection c=ds.getConnection()) {
            miembro(c,yo,amistad,false,false);
            try(PreparedStatement ps=c.prepareStatement(MESSAGES+" WHERE amistad_id=? AND m.id<? ORDER BY m.id DESC LIMIT 50")) {
                ps.setLong(1,amistad);ps.setLong(2,antes==null?Long.MAX_VALUE:antes);
                try(ResultSet r=ps.executeQuery()) { List<MensajeDirecto> list=new ArrayList<>();while(r.next()) list.add(mapear(r));Collections.reverse(list);return list; }
            }
        } catch(SQLException e) { throw fallo(e); }
    }
    public MensajeDirecto enviar(Long yo,Long amistad,String tipo,String texto,byte[] datos,String mime,Integer ms) {
        try(Connection c=ds.getConnection()) {
            c.setAutoCommit(false);
            try {
                miembro(c,yo,amistad,true,true);
                long id;
                try(PreparedStatement ps=c.prepareStatement("INSERT INTO mensaje_directo(amistad_id,emisor_id,tipo,contenido,adjunto,mime,duracion_ms) VALUES(?,?,?,?,?,?,?) RETURNING id")) {
                    ps.setLong(1,amistad);ps.setLong(2,yo);ps.setString(3,tipo);ps.setString(4,texto);ps.setBytes(5,datos);ps.setString(6,mime);ps.setObject(7,ms);
                    try(ResultSet r=ps.executeQuery()) { r.next();id=r.getLong(1); }
                }
                try(PreparedStatement ps=c.prepareStatement("UPDATE amistad SET actualizado_en=CURRENT_TIMESTAMP WHERE id=?")) { ps.setLong(1,amistad);ps.executeUpdate(); }
                MensajeDirecto mensaje=porId(c,id);c.commit();return mensaje;
            } catch(SQLException | RuntimeException e) { c.rollback();throw e; }
        } catch(SQLException e) { throw fallo(e); }
    }
    private MensajeDirecto porId(Connection c,Long id) throws SQLException {
        try(PreparedStatement ps=c.prepareStatement(MESSAGES+" WHERE m.id=?")) { ps.setLong(1,id);try(ResultSet r=ps.executeQuery()) { if(!r.next()) throw new NoEncontradoException("Mensaje no encontrado");return mapear(r); } }
    }
    public MensajeDirecto editar(Long yo,Long id,String contenido) {
        try(Connection c=ds.getConnection()) {
            c.setAutoCommit(false);
            try {
                MensajeDirecto m=porId(c,id);
                if(!m.emisorId().equals(yo)) throw new PermisoException("Solo puedes editar tus propios mensajes");
                if(!"texto".equals(m.tipo())) throw new IllegalArgumentException("Solo se puede editar el texto de un mensaje");
                miembro(c,yo,m.amistadId(),true,true);
                try(PreparedStatement ps=c.prepareStatement("UPDATE mensaje_directo SET contenido=?,editado_en=CURRENT_TIMESTAMP WHERE id=?")) { ps.setString(1,contenido);ps.setLong(2,id);ps.executeUpdate(); }
                MensajeDirecto edited=porId(c,id);c.commit();return edited;
            } catch(SQLException | RuntimeException e) { c.rollback();throw e; }
        } catch(SQLException e) { throw fallo(e); }
    }
    public void lectura(Long yo,Long amistad,long hasta) {
        try(Connection c=ds.getConnection()) {
            miembro(c,yo,amistad,false,false);
            try(PreparedStatement ps=c.prepareStatement("UPDATE mensaje_directo SET leido_en=CURRENT_TIMESTAMP WHERE amistad_id=? AND id<=? AND emisor_id<>? AND leido_en IS NULL")) { ps.setLong(1,amistad);ps.setLong(2,hasta);ps.setLong(3,yo);ps.executeUpdate(); }
        } catch(SQLException e) { throw fallo(e); }
    }
    public record Archivo(byte[] datos,String mime) {}
    public Archivo archivo(Long yo,Long id) {
        try(Connection c=ds.getConnection()) {
            MensajeDirecto m=porId(c,id);miembro(c,yo,m.amistadId(),false,false);
            try(PreparedStatement ps=c.prepareStatement("SELECT adjunto,mime FROM mensaje_directo WHERE id=? AND tipo<>'texto'")) {
                ps.setLong(1,id);try(ResultSet r=ps.executeQuery()) { if(!r.next()) throw new NoEncontradoException("Este mensaje no contiene un archivo");return new Archivo(r.getBytes(1),r.getString(2)); }
            }
        } catch(SQLException e) { throw fallo(e); }
    }
    private MensajeDirecto mapear(ResultSet r) throws SQLException {
        long id=r.getLong("id");String tipo=r.getString("tipo");
        return new MensajeDirecto(id,r.getLong("amistad_id"),r.getLong("emisor_id"),r.getString("alias"),tipo,r.getString("contenido"),tipo.equals("texto")?null:"/api/mensajes/"+id+"/archivo",r.getString("mime"),(Integer)r.getObject("duracion_ms"),instante(r,"creado_en"),instante(r,"editado_en"),instante(r,"leido_en"));
    }
    private String avatar(long id,String version) { return version==null?null:"/api/perfiles/"+id+"/avatar?v="+version; }
    private String instante(ResultSet r,String columna) throws SQLException { Timestamp t=r.getTimestamp(columna);return t==null?null:t.toInstant().toString(); }
    private AccesoDatosException fallo(SQLException e) { return new AccesoDatosException("No se pudo completar la operación de la red social",e); }
}
