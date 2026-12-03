package ec.edu.naviwired.shared.mybatis;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import java.sql.*;
public class InstantStringTypeHandler extends BaseTypeHandler<String> {
    @Override public void setNonNullParameter(PreparedStatement ps,int i,String value,JdbcType type) throws SQLException { ps.setTimestamp(i,Timestamp.from(java.time.Instant.parse(value))); }
    private String iso(Timestamp value) { return value==null?null:value.toInstant().toString(); }
    @Override public String getNullableResult(ResultSet rs,String column) throws SQLException { return iso(rs.getTimestamp(column)); }
    @Override public String getNullableResult(ResultSet rs,int column) throws SQLException { return iso(rs.getTimestamp(column)); }
    @Override public String getNullableResult(CallableStatement cs,int column) throws SQLException { return iso(cs.getTimestamp(column)); }
}
