package cn.gdeiassistant.common.migration;

import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SchoolDirectoryMigrationTest {
    private static final Path SQL = Path.of("db-init/mysql");

    private String ddl() throws IOException {
        String upgrade = Files.readString(SQL.resolve("upgrade-2026-12-27-school-directory.sql"));
        return upgrade.substring(upgrade.indexOf("CREATE TABLE IF NOT EXISTS `campus_school`")).strip();
    }

    @Test
    void freshInstallMirrorsTheAdditiveMigrationInTheApplicationSchema() throws IOException {
        String init = Files.readString(SQL.resolve("init.sql"));
        assertTrue(init.substring(init.indexOf("USE gdeiassistant;"), init.indexOf("USE gdeiassistant_data;"))
                .contains(ddl()));
    }

    @Test
    void mapperReadsOnlyEnabledRowsAndPreservesNullableConnectionFields() {
        var data = new DriverManagerDataSource("jdbc:h2:mem:schoolDirectory;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new JdbcTemplate(data);
        jdbc.execute("""
                CREATE TABLE campus_school (school_id varchar(8), auth varchar(16), name varchar(128), host varchar(253),
                    port int, tls boolean, path_prefix varchar(128), login_variant varchar(16), generation bigint, enabled int)
                """);
        jdbc.update("""
                INSERT INTO campus_school VALUES
                    ('west', 'zfsoft', 'West', 'west.example.edu.cn', NULL, false, NULL, NULL, 1, 0),
                    ('east', 'qiangzhi', 'East', 'east.example.edu.cn', 8443, true, '/edu', 'sess', 7, 1)
                """);
        var mapper = new SchoolDirectoryMapper(data);
        assertEquals(java.util.List.of(new SchoolDirectoryMapper.Row("east", "qiangzhi", "East",
                "east.example.edu.cn", 8443, true, "/edu", "sess", 7)), mapper.enabledSchools());
        jdbc.update("UPDATE campus_school SET enabled = 1 - enabled");
        assertEquals(java.util.List.of(new SchoolDirectoryMapper.Row("west", "zfsoft", "West",
                "west.example.edu.cn", null, false, null, null, 1)), mapper.enabledSchools());
    }

    private DriverManagerDataSource source(String schema) {
        return new DriverManagerDataSource(System.getenv("GDEI_UPGRADE_TEST_JDBC_BASE") + schema
                + "?sslMode=DISABLED&allowPublicKeyRetrieval=true", "root", System.getenv("GDEI_UPGRADE_TEST_PASSWORD"));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "GDEI_UPGRADE_TEST_JDBC_BASE", matches = "jdbc:mysql://127\\.0\\.0\\.1:.+")
    void repeatedMigrationPreservesRowsAndEnforcesNormalizedInstallations() throws IOException {
        var server = new JdbcTemplate(source("mysql"));
        server.execute("CREATE DATABASE gdei_directory_test");
        try {
            var data = source("gdei_directory_test");
            var jdbc = new JdbcTemplate(data);
            jdbc.execute(ddl());
            String insert = """
                    INSERT INTO campus_school (school_id, auth, name, host, port, tls, path_prefix)
                    VALUES (?, 'zfsoft', 'Example', 'west.example.edu.cn', ?, ?, ?)
                    """;
            jdbc.update(insert, "west", null, true, null);
            jdbc.execute(ddl());
            var mapper = new SchoolDirectoryMapper(data);
            assertTrue(mapper.enabledSchools().isEmpty());
            assertThrows(DuplicateKeyException.class, () -> jdbc.update(insert, "dup", null, true, null));
            assertThrows(DuplicateKeyException.class, () -> jdbc.update(insert, "dup", 443, true, null));
            jdbc.update(insert, "plain", null, false, null);
            assertThrows(DuplicateKeyException.class, () -> jdbc.update(insert, "dup", 80, false, null));
            jdbc.update(insert, "nested", 443, true, "/edu");
            jdbc.update("UPDATE campus_school SET enabled=1 WHERE school_id='west'");
            assertEquals(java.util.List.of(new SchoolDirectoryMapper.Row("west", "zfsoft", "Example",
                    "west.example.edu.cn", null, true, null, null, 1)), mapper.enabledSchools());
        } finally {
            server.execute("DROP DATABASE gdei_directory_test");
        }
    }
}
