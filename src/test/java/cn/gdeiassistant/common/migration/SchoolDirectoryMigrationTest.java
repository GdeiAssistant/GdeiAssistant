package cn.gdeiassistant.common.migration;

import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class SchoolDirectoryMigrationTest {
    private static final Path SQL = Path.of("db-init/mysql");

    private String ddl() throws IOException {
        String upgrade = Files.readString(SQL.resolve("upgrade-2026-12-27-school-directory.sql"));
        return upgrade.substring(upgrade.indexOf("CREATE TABLE IF NOT EXISTS `campus_school`")).strip();
    }

    private String healthSql() throws IOException {
        return Files.readString(SQL.resolve("upgrade-2026-12-28-school-health.sql"));
    }

    private String discoverySql() throws IOException {
        return Files.readString(SQL.resolve("upgrade-2026-12-29-school-discovery.sql"));
    }

    @Test
    void freshInstallMirrorsTheAdditiveMigrationInTheApplicationSchema() throws IOException {
        String init = Files.readString(SQL.resolve("init.sql"));
        String upgrade = healthSql() + discoverySql();
        assertTrue(init.replaceAll("\\s+", " ").contains(discoverySql().substring(discoverySql().indexOf("CREATE TABLE"))
                .strip().replaceAll("\\s+", " ")));
        String columns = Pattern.compile("ADD COLUMN ([^']+)'").matcher(upgrade).results()
                .map(match -> match.group(1)).collect(Collectors.joining(", "));
        String index = Pattern.compile("ADD (KEY [^']+)'").matcher(upgrade).results().findFirst().orElseThrow().group(1);
        String expected = ddl().replace("`created_at`", columns + ", `created_at`")
                .replace("UNIQUE KEY", index + ", UNIQUE KEY");
        assertTrue(init.substring(init.indexOf("USE gdeiassistant;"), init.indexOf("USE gdeiassistant_data;"))
                .replaceAll("\\s+", " ").contains(expected.replaceAll("\\s+", " ")));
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

    @Test
    @EnabledIfEnvironmentVariable(named = "GDEI_UPGRADE_TEST_JDBC_BASE", matches = "jdbc:mysql://127\\.0\\.0\\.1:.+")
    void discoveryMigrationPreservesManualAndDiscoveredRows() throws Exception {
        var server = new JdbcTemplate(source("mysql"));
        server.execute("CREATE DATABASE gdei_discovery_test");
        try {
            var data = source("gdei_discovery_test");
            var jdbc = new JdbcTemplate(data);
            jdbc.execute(ddl());
            jdbc.update("INSERT INTO campus_school (school_id, auth, name, host) VALUES ('abc', 'zfsoft', 'West', 'jw.example.edu.cn')");
            var mapper = new SchoolDirectoryMapper(data);
            var now = LocalDateTime.parse("2026-12-29T12:00:00");
            var migration = new ByteArrayResource((healthSql() + discoverySql())
                    .replace("`gdeiassistant`", "`gdei_discovery_test`").getBytes(StandardCharsets.UTF_8));
            try (var connection = data.getConnection()) {
                ScriptUtils.executeSqlScript(connection, migration);
                mapper.discovery(last -> {
                    assertNull(last);
                    mapper.replaceDomains(java.util.Map.of("example.edu.cn", "Example"), now);
                    mapper.insertCandidate(new SchoolDirectoryMapper.Row("xyz", "zfsoft", "Example",
                            "jw2.example.edu.cn", null, true, null, null, 1), "student");
                    return null;
                });
                ScriptUtils.executeSqlScript(connection, migration);
            }
            assertEquals(now, mapper.lastSync(false));
            assertEquals("Example", mapper.domainName("example.edu.cn"));
            assertEquals(1, mapper.discoveryRows().stream().filter(SchoolDirectoryMapper.Existing::recentStudent).count());
            assertEquals("xyz", mapper.due(now).get(0).row().id());
            assertNull(jdbc.queryForObject("SELECT origin FROM campus_school WHERE school_id='abc'", String.class));
        } finally {
            server.execute("DROP DATABASE gdei_discovery_test");
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "GDEI_UPGRADE_TEST_JDBC_BASE", matches = "jdbc:mysql://127\\.0\\.0\\.1:.+")
    void healthMigrationPreservesManualRowsAndClaimsAreConditional() throws Exception {
        var server = new JdbcTemplate(source("mysql"));
        server.execute("CREATE DATABASE gdei_health_test");
        try {
            var data = source("gdei_health_test");
            var jdbc = new JdbcTemplate(data);
            jdbc.execute(ddl());
            jdbc.update("""
                    INSERT INTO campus_school (school_id, auth, name, host, enabled)
                    VALUES ('west', 'zfsoft', 'West', 'west.example.edu.cn', 1)
                    """);
            var upgrade = new ByteArrayResource(healthSql().replace("`gdeiassistant`", "`gdei_health_test`")
                    .getBytes(StandardCharsets.UTF_8));
            var mapper = new SchoolDirectoryMapper(data);
            var now = LocalDateTime.parse("2026-12-28T12:00:00.123");
            try (var connection = data.getConnection()) {
                ScriptUtils.executeSqlScript(connection, upgrade);
                assertTrue(mapper.due(now).isEmpty());
                assertNull(mapper.change("west", old -> fail("Manual school")));
                jdbc.update("UPDATE campus_school SET managed = 1, probe_failures = 2");
                ScriptUtils.executeSqlScript(connection, upgrade);
            }
            var due = mapper.due(now).get(0);
            assertEquals(2, due.failures());
            assertTrue(due.enabled());
            assertNull(mapper.healthyPeer(due.row()));
            var lease = now.plusMinutes(2);
            var claimed = mapper.change("west", old -> due.equals(old) ? old.schedule(lease, null) : null);
            assertNotNull(claimed);
            assertTrue(mapper.due(now).isEmpty());
            var other = new SchoolDirectoryMapper(data);
            assertNull(other.change("west", old -> due.equals(old) ? old.schedule(lease, null) : null));
            assertEquals(claimed, other.due(lease).get(0));
            jdbc.update("UPDATE campus_school SET name = 'Updated'");
            assertNull(mapper.change("west", old -> claimed.equals(old) ? old.schedule(now, "OK") : null));
            var saved = other.change("west", old -> new SchoolDirectoryMapper.Health(old.row(), false,
                    now.plusDays(1), 3, now, null, "CAPTCHA", 0, null));
            assertNotNull(saved);
            assertFalse(saved.enabled());
            assertEquals(2, mapper.due(now.plusDays(1)).get(0).row().generation());
            jdbc.update("UPDATE campus_school SET managed = 0");
            assertNull(mapper.change("west", old -> fail("Unmanaged during probe")));
        } finally {
            server.execute("DROP DATABASE gdei_health_test");
        }
    }
}
