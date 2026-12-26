package cn.gdeiassistant.core.admin.mapper;

import cn.gdeiassistant.core.admin.pojo.entity.ContentReportEntity;
import org.apache.ibatis.builder.xml.XMLConfigBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AdminReportMapperIntegrationTest {

    @Test
    void pendingReportsAreCountedPerReporterAndTargetUntilHandled() {
        var source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        new JdbcTemplate(source).execute("CREATE TABLE content_report(id BIGINT AUTO_INCREMENT PRIMARY KEY,"
                + "module VARCHAR(32),target_id VARCHAR(64),reporter_username VARCHAR(24),reason VARCHAR(64),"
                + "detail VARCHAR(300),status TINYINT DEFAULT 0,handler_username VARCHAR(24),"
                + "action_taken VARCHAR(128),created_at TIMESTAMP,handled_at TIMESTAMP)");
        var config = new XMLConfigBuilder(getClass().getResourceAsStream("/mybatis-config.xml")).parse();
        config.setEnvironment(new Environment("reports", new JdbcTransactionFactory(), source));
        config.addMapper(AdminReportMapper.class);
        try (SqlSession session = new SqlSessionFactoryBuilder().build(config).openSession(true)) {
            AdminReportMapper mapper = session.getMapper(AdminReportMapper.class);
            ContentReportEntity report = new ContentReportEntity();
            report.setModule("topic");
            report.setTargetId("9");
            report.setReporterUsername("alice");
            report.setReason("spam");
            mapper.insertReport(report);

            assertEquals(1, mapper.countPendingByReporter("topic", "9", "alice"));
            assertEquals(0, mapper.countPendingByReporter("topic", "9", "bob"));
            assertEquals(0, mapper.countPendingByReporter("secret", "9", "alice"));

            mapper.updateReportStatus(report.getId(), 1, "admin", "removed");
            assertEquals(0, mapper.countPendingByReporter("topic", "9", "alice"));
        }
    }
}
