package cn.gdeiassistant.core.userlogin.repository;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.util.List;

@Repository
public class SchoolDirectoryMapper {
    public record Row(String id, String auth, String name, String host, Integer port, boolean ssl,
                      String pathPrefix, String loginVariant, long generation) { }

    private final JdbcTemplate jdbc;

    // Keep directory rows out of the application's MyBatis stdout result tracing.
    public SchoolDirectoryMapper(@Qualifier("appDataSource") DataSource source) {
        jdbc = new JdbcTemplate(source);
        jdbc.setQueryTimeout(5);
    }

    public List<Row> enabledSchools() {
        return jdbc.query("""
                SELECT school_id, auth, name, host, port, ssl, path_prefix, login_variant, generation
                FROM campus_school WHERE enabled = 1
                """, (rs, index) -> new Row(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getObject(5, Integer.class), rs.getBoolean(6), rs.getString(7),
                rs.getString(8), rs.getLong(9)));
    }
}
