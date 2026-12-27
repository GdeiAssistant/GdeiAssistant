package cn.gdeiassistant.core.campus;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

public class SchoolHealthDatabase extends DriverManagerDataSource {
    public SchoolHealthDatabase() {
        super("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        new JdbcTemplate(this).execute("""
                CREATE TABLE campus_school (
                    school_id varchar(8) primary key, auth varchar(16) default 'zfsoft', name varchar(128) default 'West',
                    host varchar(253), port int, tls tinyint default 1, path_prefix varchar(128), login_variant varchar(16),
                    generation bigint default 1, enabled tinyint default 0, managed tinyint default 0,
                    probe_failures int default 0, first_failure_at datetime(3), last_pass_at datetime(3),
                    next_probe_at datetime(3), last_result varchar(32), login_failures int default 0,
                    last_login_failure_at datetime(3))
                """);
    }

    public void enableDiscovery() {
        var jdbc = new JdbcTemplate(this);
        jdbc.execute("ALTER TABLE campus_school ADD origin varchar(16)");
        jdbc.execute("ALTER TABLE campus_school ADD created_at timestamp DEFAULT CURRENT_TIMESTAMP");
        jdbc.execute("CREATE TABLE campus_school_domain (`domain` varchar(70) PRIMARY KEY, name varchar(128), seen_at datetime)");
    }
}
