package cn.gdeiassistant.core.deletion.service;

import cn.gdeiassistant.common.account.AccountClosure;
import cn.gdeiassistant.core.delivery.mapper.DeliveryMapper;
import cn.gdeiassistant.core.delivery.service.DeliveryAccountContributor;
import cn.gdeiassistant.core.express.mapper.ExpressMapper;
import cn.gdeiassistant.core.express.service.ExpressAccountContributor;
import cn.gdeiassistant.core.ipaddress.mapper.IPAddressMapper;
import cn.gdeiassistant.core.ipaddress.service.IPAddressAccountContributor;
import cn.gdeiassistant.core.lostandfound.mapper.LostAndFoundMapper;
import cn.gdeiassistant.core.lostandfound.service.LostAndFoundAccountContributor;
import cn.gdeiassistant.core.marketplace.mapper.MarketplaceMapper;
import cn.gdeiassistant.core.marketplace.service.MarketplaceAccountContributor;
import cn.gdeiassistant.core.photograph.mapper.PhotographMapper;
import cn.gdeiassistant.core.photograph.service.PhotographAccountContributor;
import cn.gdeiassistant.core.secret.mapper.SecretMapper;
import cn.gdeiassistant.core.secret.service.SecretAccountContributor;
import cn.gdeiassistant.core.topic.mapper.TopicMapper;
import cn.gdeiassistant.core.topic.service.TopicAccountContributor;
import org.apache.ibatis.logging.nologging.NoLoggingImpl;
import org.apache.ibatis.builder.xml.XMLConfigBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Runs the account-closure statements: the closed account leaves no name or contact detail behind. */
class AccountPurgeMapperTest {

    private static final AccountClosure CLOSURE = new AccountClosure("alice", "del_x_0", 1L);
    private static final List<String> NAME_ONLY = List.of("secret_content", "secret_comment", "secret_like",
            "photograph", "photograph_comment", "photograph_like", "topic", "topic_like",
            "express_comment", "express_like", "express_guess", "delivery_trade");

    private JdbcTemplate db;
    private SqlSession session;
    private Configuration config;

    @BeforeEach
    void setUp() {
        var source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        db = new JdbcTemplate(source);
        for (String table : NAME_ONLY) {
            db.execute("CREATE TABLE " + table + "(username VARCHAR(24))");
            db.update("INSERT INTO " + table + " VALUES('alice'),('bob')");
        }
        db.execute("CREATE TABLE express(username VARCHAR(24),nickname VARCHAR(20),realname VARCHAR(20))");
        db.update("INSERT INTO express VALUES('alice','a','A'),('bob','b','B')");
        db.execute("CREATE TABLE ershou(username VARCHAR(24),qq VARCHAR(20),phone VARCHAR(11))");
        db.update("INSERT INTO ershou VALUES('alice','1','2'),('bob','1','2')");
        db.execute("CREATE TABLE lostandfound(username VARCHAR(24),qq VARCHAR(20),wechat VARCHAR(20),phone VARCHAR(11))");
        db.update("INSERT INTO lostandfound VALUES('alice','1','2','3'),('bob','1','2','3')");
        db.execute("CREATE TABLE delivery_order(username VARCHAR(24),number VARCHAR(64) NOT NULL,phone VARCHAR(11) NOT NULL,"
                + "address VARCHAR(50) NOT NULL,remarks VARCHAR(100) NOT NULL)");
        db.update("INSERT INTO delivery_order VALUES('alice','1','2','3','4'),('bob','1','2','3','4')");
        db.execute("CREATE TABLE ip_log(username VARCHAR(24),ip VARCHAR(45))");
        db.update("INSERT INTO ip_log VALUES('alice','192.0.2.1'),('bob','192.0.2.2')");

        config = new XMLConfigBuilder(getClass().getResourceAsStream("/mybatis-config.xml")).parse();
        config.setEnvironment(new Environment("purge", new JdbcTransactionFactory(), source));
        for (Class<?> mapper : List.of(SecretMapper.class, PhotographMapper.class, TopicMapper.class, ExpressMapper.class,
                MarketplaceMapper.class, LostAndFoundMapper.class, DeliveryMapper.class, IPAddressMapper.class)) {
            config.addMapper(mapper);
        }
        session = new SqlSessionFactoryBuilder().build(config).openSession(true);
    }

    @AfterEach
    void close() {
        session.close();
    }

    @Test
    void closureRemovesNamesAndContactDetailsOfThatAccountOnly() {
        for (var contributor : List.of(
                new SecretAccountContributor(session.getMapper(SecretMapper.class)),
                new PhotographAccountContributor(session.getMapper(PhotographMapper.class)),
                new TopicAccountContributor(session.getMapper(TopicMapper.class)),
                new ExpressAccountContributor(session.getMapper(ExpressMapper.class)),
                new MarketplaceAccountContributor(session.getMapper(MarketplaceMapper.class)),
                new LostAndFoundAccountContributor(session.getMapper(LostAndFoundMapper.class)),
                new DeliveryAccountContributor(session.getMapper(DeliveryMapper.class)),
                new IPAddressAccountContributor(session.getMapper(IPAddressMapper.class)))) {
            contributor.purge(CLOSURE);
            contributor.cleanupAfterCommit(CLOSURE);
        }

        for (String table : NAME_ONLY) {
            assertEquals(List.of("bob", "del_x_0"),
                    db.queryForList("SELECT username FROM " + table + " ORDER BY username", String.class), table);
        }
        assertEquals(1, count("ershou WHERE username='del_x_0' AND qq IS NULL AND phone IS NULL"));
        assertEquals(1, count("ershou WHERE username='bob' AND qq='1' AND phone='2'"));
        assertEquals(1, count("lostandfound WHERE username='del_x_0' AND qq IS NULL AND wechat IS NULL AND phone IS NULL"));
        assertEquals(1, count("lostandfound WHERE username='bob' AND wechat='2'"));
        assertEquals(1, count("delivery_order WHERE username='del_x_0' AND number='' AND phone='' AND address='' AND remarks=''"));
        assertEquals(1, count("delivery_order WHERE username='bob' AND number='1' AND address='3'"));
        assertEquals(List.of("bob"), db.queryForList("SELECT username FROM ip_log", String.class));
    }

    @Test
    void statementsAndResultsAreNotLogged() {
        assertEquals(NoLoggingImpl.class, config.getLogImpl());
    }

    private int count(String from) {
        return db.queryForObject("SELECT COUNT(*) FROM " + from, Integer.class);
    }
}
