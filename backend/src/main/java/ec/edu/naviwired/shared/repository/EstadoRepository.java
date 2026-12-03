package ec.edu.naviwired.shared.repository;
import javax.sql.DataSource;
import java.sql.*;
import org.springframework.stereotype.Repository;
@Repository
public class EstadoRepository {
    private final DataSource ds;
    public EstadoRepository(DataSource ds) { this.ds=ds; }
    public boolean disponible() {
        try(Connection c=ds.getConnection()) { return c.isValid(2); }
        catch(SQLException e) { return false; }
    }
}
