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
            SELECT school_id, auth, name, host, port, ssl, path_prefix, login_variant, generation,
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
                SELECT school_id, auth, name, host, port, ssl, path_prefix, login_variant, generation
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

    public boolean peerPassed(Health school) {
        LocalDateTime since = school.first() == null ? school.passed() : school.first();
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM campus_school WHERE managed = 1 AND auth = ? AND school_id <> ?
                  AND last_pass_at IS NOT NULL AND (? IS NULL OR last_pass_at > ?)
                """, Integer.class, school.row().auth(), school.row().id(), since, since) > 0;
    }

    // Serialize only the local read/compare/write. Never keep a transaction across a probe.
    public Health change(String id, UnaryOperator<Health> transition) {
        return transaction.execute(status -> {
            var rows = jdbc.query(MANAGED + " AND school_id = ? FOR UPDATE", this::health, id);
            if (rows.isEmpty()) return null;
            Health old = rows.get(0);
            Health next = transition.apply(old);
            if (next == null) return null;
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
}
