package cn.gdeiassistant.core.userlogin.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper.Row;
import cn.gdeiassistant.core.userlogin.service.CampusProperties.*;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SchoolDirectoryTest {
    private static final String HOST = "west.example.edu.cn";
    private final SchoolDirectoryMapper mapper = mock(SchoolDirectoryMapper.class);
    private final AtomicLong now = new AtomicLong();
    private final CampusProperties properties = new CampusProperties("gdei", Map.of(
            "fixed", new School("Fixed", "zfsoft", true, List.of("academic"),
                    new AdapterSchool("fixed.example.edu.cn", null, true, null, null, null)),
            "closed", new School("Closed", "zfsoft", false, null,
                    new AdapterSchool("Closed.example.edu.cn", 8443, false, null, null, "/a"))),
            new Adapters(new Adapter("https://adapter.example.edu.cn", "a".repeat(32), 1000)));

    private SchoolDirectory directory() {
        return directory(mapper);
    }

    private SchoolDirectory directory(SchoolDirectoryMapper source) {
        Clock clock = mock(Clock.class);
        when(clock.millis()).thenAnswer(call -> now.get());
        var encryption = mock(StringEncryptUtils.class);
        when(encryption.isActive()).thenReturn(true);
        return new SchoolDirectory(properties, new SchoolDirectory.Options(true, 1),
                Optional.of(source), Optional.of(encryption), Optional.of(clock));
    }

    private Row row(String id, String host) {
        return new Row(id, "zfsoft", "Example", host, null, true, null, null, 1);
    }

    @Test
    void reservesDisabledIdsAndInstallationsAndValidatesBeforePublishing() {
        var directory = directory();
        var invalidHosts = Stream.of("127.0.0.1", "*.example.edu.cn", "edu.cn", HOST + ".", HOST + ":443",
                "West.example.edu.cn", "_x.example.edu.cn", "é.example.edu.cn", "a..example.edu.cn",
                "-x.example.edu.cn", "x-.example.edu.cn", "a".repeat(64) + ".example.edu.cn",
                ("a".repeat(60) + ".").repeat(4) + "example.edu.cn",
                "west.example.edu.cn.invalid").map(host -> row("invalid", host));
        var rows = Stream.of(row("demo", HOST), row("gdei", HOST), row("closed", HOST), row("fixed", HOST),
                row("Bad", HOST), row("a", HOST), row("same", "fixed.example.edu.cn"),
                new Row("dup", "zfsoft", "Dup", "closed.example.edu.cn", 8443, true, "/a", null, 1),
                new Row("low", "zfsoft", "Low", HOST, 0, true, null, null, 1),
                new Row("high", "zfsoft", "High", HOST, 65536, true, null, null, 1),
                new Row("path", "zfsoft", "Path", HOST, null, true, "/a/..", null, 1),
                new Row("mode", "zfsoft", "Mode", HOST, null, true, null, "sess", 1),
                new Row("other", "qiangzhi", "Other", HOST, null, true, null, null, 1),
                new Row("unknown", "gdei-cas", "Unknown", HOST, null, true, null, null, 1),
                new Row("blank", "zfsoft", " \t", HOST, null, true, null, null, 1),
                new Row("absent", "zfsoft", null, HOST, null, true, null, null, 1),
                new Row("valid", "zfsoft", "Example", HOST, 65535, false, "/a", null, 1));
        when(mapper.enabledSchools()).thenReturn(Stream.concat(invalidHosts, rows).toList());
        assertEquals(properties.bindingFor("fixed"), directory.bindingFor("fixed"));
        assertFalse(directory.academicEnabled("closed"));
        verifyNoInteractions(mapper);
        assertThat(directory.additional()).containsOnlyKeys("valid");
        assertThrows(UnsupportedOperationException.class, () -> directory.additional().clear());
        assertTrue(directory.academicEnabled("valid"));
    }

    @Test
    void retriesOncePerIntervalAndWarnsOncePerFailureStreakWithoutData() {
        var directory = directory();
        var error = new IllegalStateException(HOST);
        when(mapper.enabledSchools()).thenReturn(List.of(row("west", HOST))).thenThrow(error, error)
                .thenReturn(List.of(row("bad", HOST + "."), row("east", HOST))).thenThrow(error);
        Logger log = (Logger) LoggerFactory.getLogger(SchoolDirectory.class);
        var events = new ListAppender<ILoggingEvent>();
        events.start();
        log.addAppender(events);
        try {
            var first = directory.additional();
            for (int i = 1; i <= 2; i++) {
                now.addAndGet(1000);
                assertSame(first, directory.additional());
                now.addAndGet(999);
                assertSame(first, directory.additional());
            }
            now.addAndGet(1000);
            assertThat(directory.additional()).containsOnlyKeys("east");
            now.addAndGet(1000);
            assertThat(directory.additional()).containsOnlyKeys("east");
            verify(mapper, times(5)).enabledSchools();
            assertThat(events.list).extracting(ILoggingEvent::getFormattedMessage).containsExactly(
                    "School directory refresh failed", "Invalid directory school id=bad", "School directory refresh failed");
            assertThat(events.list).allMatch(event -> event.getThrowableProxy() == null);
        } finally {
            log.detachAppender(events);
        }
    }

    @Test
    void coldLookupsWaitForTheSameLoadWhileConfiguredSchoolsRemainAvailable() throws Exception {
        var directory = directory();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var lookup = new CountDownLatch(1);
        when(mapper.enabledSchools()).thenAnswer(call -> {
            started.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            now.set(800);
            return List.of(row("west", HOST));
        }).thenReturn(List.of());
        var pool = Executors.newFixedThreadPool(2);
        try {
            var load = pool.submit(directory::additional);
            assertTrue(started.await(2, TimeUnit.SECONDS));
            assertEquals(properties.bindingFor("fixed"), directory.bindingFor("fixed"));
            var waiting = pool.submit(() -> {
                lookup.countDown();
                return directory.bindingFor("west");
            });
            assertTrue(lookup.await(2, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> waiting.get(150, TimeUnit.MILLISECONDS));
            release.countDown();
            assertEquals(load.get(2, TimeUnit.SECONDS).get("west").binding(), waiting.get(2, TimeUnit.SECONDS));
            verify(mapper).enabledSchools();
            now.set(1000);
            assertNull(directory.bindingFor("west"));
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void jdbcTimeoutReleasesTheGuardAndRetriesFromQueryStart() throws Exception {
        var source = mock(DataSource.class);
        var connection = mock(Connection.class);
        var statement = mock(Statement.class);
        when(source.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery(anyString())).thenAnswer(call -> {
            now.set(800);
            throw new SQLTimeoutException();
        }).thenReturn(mock(ResultSet.class));
        var directory = directory(new SchoolDirectoryMapper(source));
        assertTrue(directory.additional().isEmpty());
        var calls = inOrder(statement);
        calls.verify(statement).setQueryTimeout(5);
        calls.verify(statement).executeQuery(anyString());
        now.set(999);
        assertTrue(directory.additional().isEmpty());
        verify(statement).executeQuery(anyString());
        now.set(1000);
        var pool = Executors.newSingleThreadExecutor();
        try {
            assertNull(pool.submit(() -> directory.bindingFor("west")).get(2, TimeUnit.SECONDS));
            verify(statement, times(2)).executeQuery(anyString());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void readersUseOldSnapshotWhileOneRequestRefreshes() throws Exception {
        var directory = directory();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(mapper.enabledSchools()).thenReturn(List.of(row("west", HOST))).thenAnswer(call -> {
            started.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            return List.of(row("east", HOST));
        });
        assertThat(directory.additional()).containsOnlyKeys("west");
        now.set(1000);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var refresh = pool.submit(directory::additional);
            assertTrue(started.await(2, TimeUnit.SECONDS));
            assertThat(pool.submit(directory::additional).get(2, TimeUnit.SECONDS)).containsOnlyKeys("west");
            release.countDown();
            assertThat(refresh.get(2, TimeUnit.SECONDS)).containsOnlyKeys("east");
            verify(mapper, times(2)).enabledSchools();
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }
}
