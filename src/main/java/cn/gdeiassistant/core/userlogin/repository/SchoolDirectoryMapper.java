package cn.gdeiassistant.core.userlogin.repository;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;

@Repository
public class SchoolDirectoryMapper {
    public record Row(String id, String auth, String name, String host, Integer port, boolean ssl,
                      String pathPrefix, String loginVariant, long generation) { }

    public record Health(Row row, boolean enabled, LocalDateTime next, int failures, LocalDateTime first,
                         LocalDateTime passed, String result, int strikes, LocalDateTime lastStrike) {
        public Health schedule(LocalDateTime time, String reason) {
            return new Health(row, enabled, time, failures, first, passed, reason, strikes, lastStrike);
        }
    }

    private static final String MANAGED = """
            SELECT school_id, auth, name, host, port, tls, path_prefix, login_variant, generation,
                   enabled, next_probe_at, probe_failures, first_failure_at, last_pass_at, last_result,
                   login_failures, last_login_failure_at FROM campus_school WHERE managed = 1
            """;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    // Keep directory rows out of the application's MyBatis stdout result tracing.
    public SchoolDirectoryMapper(@Qualifier("appDataSource") DataSource source) {
        transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
        jdbc = new JdbcTemplate(source);
        jdbc.setQueryTimeout(5);
    }

    public List<Row> enabledSchools() {
        return jdbc.query("""
                SELECT school_id, auth, name, host, port, tls, path_prefix, login_variant, generation
                FROM campus_school WHERE enabled = 1
                """, (rs, index) -> school(rs));
    }

    private Row school(ResultSet rs) throws SQLException {
        return new Row(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getObject(5, Integer.class), rs.getBoolean(6), rs.getString(7),
                rs.getString(8), rs.getLong(9));
    }

    private Health health(ResultSet rs, int index) throws SQLException {
        return new Health(school(rs), rs.getBoolean(10), rs.getObject(11, LocalDateTime.class), rs.getInt(12),
                rs.getObject(13, LocalDateTime.class), rs.getObject(14, LocalDateTime.class), rs.getString(15),
                rs.getInt(16), rs.getObject(17, LocalDateTime.class));
    }

    public List<Health> due(LocalDateTime now) {
        return jdbc.query(MANAGED + """
                AND (next_probe_at IS NULL OR next_probe_at <= ?) ORDER BY next_probe_at, school_id
                """, this::health, now);
    }

    /** The most recently healthy school on the same adapter. */
    public Row healthyPeer(Row school) {
        var peers = jdbc.query(MANAGED + """
                AND enabled = 1 AND auth = ? AND school_id <> ? AND last_pass_at IS NOT NULL
                ORDER BY last_pass_at DESC, school_id LIMIT 1
                """, this::health, school.auth(), school.id());
        return peers.isEmpty() ? null : peers.get(0).row();
    }

    // Serialize only the local read/compare/write. Never keep a transaction across a probe.
    public Health change(String id, UnaryOperator<Health> transition) {
        return transaction.execute(status -> {
            var rows = jdbc.query(MANAGED + " AND school_id = ? FOR UPDATE", this::health, id);
            if (rows.isEmpty()) return null;
            Health old = rows.get(0);
            Health next = transition.apply(old);
            if (next == null) return null;
            // A school that moved keeps its new address when the old one answers again.
            if (!old.enabled() && next.enabled() && replaced(old.row())) next = old.schedule(next.next(), "REPLACED");
            int updated = jdbc.update("""
                    UPDATE campus_school SET enabled = ?, generation = generation + ?, next_probe_at = ?,
                        probe_failures = ?, first_failure_at = ?, last_pass_at = ?, last_result = ?,
                        login_failures = ?, last_login_failure_at = ?
                    WHERE managed = 1 AND school_id = ? AND generation = ?
                      AND (next_probe_at = ? OR (next_probe_at IS NULL AND ? IS NULL))
                    """, next.enabled(), old.enabled() && !next.enabled() ? 1 : 0, next.next(),
                    next.failures(), next.first(), next.passed(), next.result(), next.strikes(), next.lastStrike(),
                    id, old.row().generation(), old.next(), old.next());
            return updated == 1 ? next : null;
        });
    }

    private boolean replaced(Row row) {
        return !jdbc.queryForList("SELECT school_id FROM campus_school WHERE enabled = 1 AND name = ? AND school_id <> ?",
                String.class, row.name(), row.id()).isEmpty();
    }

    public record Existing(Row row, boolean enabled, int failures, boolean recentStudent) { }

    // Every domain has the same timestamp. Lock the first one to serialize admissions across instances.
    public LocalDateTime lastSync(boolean lock) {
        var times = jdbc.query("SELECT seen_at FROM campus_school_domain ORDER BY `domain` LIMIT 1"
                + (lock ? " FOR UPDATE" : ""), (rs, i) -> rs.getObject(1, LocalDateTime.class));
        return times.isEmpty() ? null : times.get(0);
    }

    public <T> T discovery(Function<LocalDateTime, T> work) {
        return transaction.execute(status -> work.apply(lastSync(true)));
    }

    public void replaceDomains(Map<String, String> domains, LocalDateTime now) {
        jdbc.update("DELETE FROM campus_school_domain");
        jdbc.batchUpdate("INSERT INTO campus_school_domain (`domain`, name, seen_at) VALUES (?, ?, ?)",
                domains.entrySet(), 250, (ps, entry) -> {
                    ps.setString(1, entry.getKey());
                    ps.setString(2, entry.getValue());
                    ps.setObject(3, now);
                });
    }

    public String domainName(String domain) {
        var names = jdbc.queryForList("SELECT name FROM campus_school_domain WHERE `domain` = ? FOR UPDATE",
                String.class, domain);
        return names.isEmpty() ? null : names.get(0);
    }

    public List<Existing> discoveryRows() {
        return jdbc.query("""
                SELECT school_id, auth, name, host, port, tls, path_prefix, login_variant, generation,
                       enabled, probe_failures, origin = 'student' AND created_at >= CURRENT_TIMESTAMP - INTERVAL '1' DAY
                FROM campus_school FOR UPDATE
                """, (rs, i) -> new Existing(school(rs), rs.getBoolean(10), rs.getInt(11), rs.getBoolean(12)));
    }

    public void insertCandidate(Row row, String origin) {
        jdbc.update("""
                INSERT INTO campus_school (school_id, auth, name, host, tls, path_prefix, managed, enabled, origin)
                VALUES (?, ?, ?, ?, ?, ?, 1, 0, ?)
                """, row.id(), row.auth(), row.name(), row.host(), row.ssl(), row.pathPrefix(), origin);
    }
}
