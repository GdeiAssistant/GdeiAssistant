package cn.gdeiassistant.core.userlogin.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.campus.SchoolHealthDatabase;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper.Health;
import cn.gdeiassistant.core.userlogin.service.CampusProperties.*;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient.ProbeResult;
import cn.gdeiassistant.scheduler.SchoolHealthScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.*;

import static cn.gdeiassistant.integration.campusadapter.CampusAdapterClient.ProbeResult.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SchoolHealthServiceTest {
    private final SchoolHealthDatabase source = new SchoolHealthDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(source);
    private final SchoolDirectoryMapper mapper = new SchoolDirectoryMapper(source);
    private final CampusAdapterClient client = mock(CampusAdapterClient.class);
    private final Clock clock = mock(Clock.class);
    private LocalDateTime now = LocalDateTime.parse("2026-12-28T12:00:00");
    private final CampusProperties properties = new CampusProperties("gdei", Map.of(
            "fixed", new School("Fixed", "zfsoft", true, List.of("academic"),
                    new AdapterSchool("fixed.example.edu.cn", null, true, null, null, null))),
            new Adapters(new Adapter("https://adapter.invalid", "a".repeat(32), 1000)));
    private SchoolDirectory directory;
    private SchoolHealthService service;

    @BeforeEach
    void setup() {
        when(clock.millis()).thenAnswer(call -> now.toInstant(ZoneOffset.UTC).toEpochMilli());
        var encryption = mock(StringEncryptUtils.class);
        when(encryption.isActive()).thenReturn(true);
        directory = new SchoolDirectory(properties, new SchoolDirectory.Options(true, 3600),
                Optional.of(mapper), Optional.of(encryption), Optional.of(clock));
        service = service(mapper, Runnable::run);
    }

    private SchoolHealthService service(SchoolDirectoryMapper repository, Executor feedback) {
        return new SchoolHealthService(repository, directory, properties, Map.of("zfsoftAdapterClient", client),
                clock, feedback);
    }

    private void insert(String id, boolean enabled) {
        jdbc.update("INSERT INTO campus_school (school_id, name, host, enabled, managed) VALUES (?, ?, ?, ?, 1)",
                id, id, id + ".example.edu.cn", enabled);
    }

    private Health west() {
        return mapper.due(now.plusYears(1)).stream().filter(h -> h.row().id().equals("west")).findFirst().orElseThrow();
    }

    private void probe(ProbeResult result) {
        doReturn(result).when(client).probe(any());
        service.checkDue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void definitiveBackoffThenRecoveryAndOnlyTransitionsAreLogged(boolean enabled) {
        insert("west", enabled);
        var logger = (Logger) LoggerFactory.getLogger(SchoolHealthService.class);
        var events = new ListAppender<ILoggingEvent>();
        events.start();
        logger.addAppender(events);
        try {
            var first = now;
            int failures = 0;
            for (int hours : List.of(1, 6, 24, 48, 96, 168, 168)) {
                assertEquals(enabled && failures < 3, directory.bindingFor("west") != null);
                probe(NO_FORM);
                var state = west();
                assertEquals(++failures, state.failures());
                assertEquals(first, state.first());
                assertNull(state.passed());
                assertEquals("NO_FORM", state.result());
                assertEquals(enabled && failures < 3, state.enabled());
                assertEquals(state.enabled(), directory.bindingFor("west") != null);
                assertEquals(enabled && failures >= 3 ? 2 : 1, state.row().generation());
                assertEquals(now.plusHours(hours), state.next());
                now = state.next();
            }
            assertNull(directory.bindingFor("west"));
            probe(OK);
            assertNotNull(directory.bindingFor("west"));
            var state = west();
            assertEquals(0, state.failures());
            assertNull(state.first());
            assertEquals(now, state.passed());
            assertEquals(now.plusHours(48), state.next());
            assertEquals(enabled ? 2 : 1, state.row().generation());
            now = state.next();
            probe(OK);
            assertThat(events.list).hasSize(enabled ? 2 : 1);
            if (enabled) assertEquals("School id=west enabled=true -> false reason=NO_FORM",
                    events.list.get(0).getFormattedMessage());
            assertEquals("School id=west enabled=false -> true reason=OK",
                    events.list.get(events.list.size() - 1).getFormattedMessage());
        } finally {
            logger.detachAppender(events);
            events.stop();
        }
    }

    @Test
    void oldAddressOfAMovedSchoolReturnsOnlyWhenTheNewOneIsGone() {
        insert("west", false);
        insert("moved", true);
        jdbc.update("UPDATE campus_school SET name = 'West', probe_failures = 3 WHERE school_id = 'west'");
        jdbc.update("UPDATE campus_school SET name = 'West', next_probe_at = ? WHERE school_id = 'moved'", now.plusYears(2));
        probe(OK);
        assertFalse(west().enabled());
        assertEquals("REPLACED", west().result());
        assertEquals(3, west().failures());
        assertEquals(now.plusHours(48), west().next());

        jdbc.update("UPDATE campus_school SET enabled = 0 WHERE school_id = 'moved'");
        now = now.plusHours(48);
        probe(OK);
        assertTrue(west().enabled());
        assertEquals(0, west().failures());
    }

    private void unreachable(String... ids) {
        doAnswer(call -> List.of(ids).contains(call.<CampusAdapterClient.School>getArgument(0).id())
                ? UPSTREAM_UNAVAILABLE : OK).when(client).probe(any());
    }

    private void onlyWestIsDue() {
        jdbc.update("UPDATE campus_school SET last_pass_at = ?, next_probe_at = ?", now, now.plusYears(2));
        jdbc.update("UPDATE campus_school SET next_probe_at = NULL WHERE school_id = 'west'");
    }

    @Test
    void outageNeverAdvancesCountersEvenAfterEarlierPasses() {
        insert("west", true);
        insert("east", true);
        onlyWestIsDue();
        jdbc.update("UPDATE campus_school SET probe_failures = 2, first_failure_at = ? WHERE school_id = 'west'", now.minusDays(1));
        unreachable("west", "east");
        for (int i = 0; i < 4; i++) {
            service.checkDue();
            assertEquals(2, west().failures());
            assertEquals("INFRASTRUCTURE", west().result());
            assertEquals(now.plusMinutes(30), west().next());
            assertEquals(2, mapper.enabledSchools().size());
            now = west().next();
        }
    }

    @Test
    void deadSchoolIsWithdrawnWhileAnotherOneAnswers() {
        insert("west", true);
        insert("east", true);
        onlyWestIsDue();
        unreachable("west");
        for (int i = 1; i <= 3; i++) {
            service.checkDue();
            assertEquals(i, west().failures());
            assertEquals("UPSTREAM_UNAVAILABLE", west().result());
            now = west().next();
        }
        assertFalse(west().enabled());
        assertEquals(2, west().row().generation());
        assertEquals("east", mapper.enabledSchools().get(0).id());
        verify(client, times(6)).probe(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"managed = 0", "enabled = 0", "auth = 'qiangzhi'", "last_pass_at = NULL"})
    void controlSchoolMustBeManagedEnabledHealthyAndOnTheSameAdapter(String edit) {
        insert("west", true);
        insert("east", true);
        onlyWestIsDue();
        jdbc.update("UPDATE campus_school SET " + edit + " WHERE school_id = 'east'");
        unreachable("west");
        service.checkDue();
        assertEquals(0, west().failures());
        verify(client).probe(any());
    }

    @Test
    void rejectedHostsAreRetriedDailyWithoutCounting() {
        insert("west", true);
        insert("east", true);
        for (int i = 0; i < 4; i++) {
            probe(SCHOOL_NOT_ALLOWED);
            assertEquals(0, west().failures());
            assertEquals(now.plusHours(24), west().next());
            now = west().next();
        }
        assertEquals(2, mapper.enabledSchools().size());
    }

    @Test
    void storedTimesHaveNoFractionSoEveryJdbcSettingKeepsClaimsEqual() {
        now = now.plusNanos(123_000_000);
        insert("west", false);
        when(client.probe(any())).thenAnswer(call -> {
            assertEquals(0, west().next().getNano());
            return OK;
        });
        service.checkDue();
        assertTrue(west().enabled());
        assertEquals(0, west().passed().getNano());
    }

    @Test
    void excludesManualConfiguredAndInvalidRowsBeforeTakingFourOldest() {
        for (String id : List.of("demo", "fixed", "same", "Bad", "manual", "aa", "bb", "cc", "dd", "ee")) insert(id, true);
        jdbc.update("UPDATE campus_school SET managed = 0 WHERE school_id = 'manual'");
        jdbc.update("UPDATE campus_school SET host = 'fixed.example.edu.cn' WHERE school_id = 'same'");
        for (String id : List.of("aa", "bb", "cc", "dd", "ee")) {
            jdbc.update("UPDATE campus_school SET next_probe_at = ? WHERE school_id = ?", now.minusHours(id.charAt(0)), id);
        }
        var ids = new java.util.ArrayList<String>();
        when(client.probe(any())).thenAnswer(call -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            ids.add(call.<CampusAdapterClient.School>getArgument(0).id());
            return OK;
        });
        service.checkDue();
        assertEquals(List.of("ee", "dd", "cc", "bb"), ids);
        assertEquals(5, jdbc.queryForObject("SELECT COUNT(*) FROM campus_school WHERE next_probe_at IS NULL", Integer.class));
        assertEquals(4, jdbc.queryForObject("SELECT COUNT(*) FROM campus_school WHERE last_result = 'OK'", Integer.class));
    }

    @Test
    void simultaneousSchedulersWithTheSameDueSnapshotOnlyProbeOnce() throws Exception {
        insert("west", true);
        var barrier = new CyclicBarrier(2);
        var repository = new SchoolDirectoryMapper(source) {
            @Override public List<Health> due(LocalDateTime time) {
                var due = super.due(time);
                try {
                    barrier.await(5, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
                return due;
            }
        };
        var pool = Executors.newFixedThreadPool(2);
        when(client.probe(any())).thenReturn(INVALID_PAGE);
        try {
            var one = new SchoolHealthScheduler(service(repository, Runnable::run));
            var two = new SchoolHealthScheduler(service(repository, Runnable::run));
            var first = pool.submit(one::checkDue);
            var second = pool.submit(two::checkDue);
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
            verify(client).probe(any());
            assertEquals(1, west().failures());
        } finally {
            pool.shutdownNow();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"managed = 0", "name = 'Edited'", "host = 'new.example.edu.cn'", "tls = 0",
            "generation = 2", "login_failures = 1", "next_probe_at = NULL"})
    void completionCannotOverwriteEdits(String edit) {
        insert("west", false);
        when(client.probe(any())).thenAnswer(call -> {
            assertTrue(mapper.due(now).isEmpty());
            jdbc.update("UPDATE campus_school SET " + edit);
            return OK;
        });
        service.checkDue();
        assertTrue(mapper.enabledSchools().isEmpty());
        assertNull(jdbc.queryForObject("SELECT last_result FROM campus_school", String.class));
    }

    @Test
    void expiredClaimCanBeReclaimedAndLateResultIsIgnored() {
        insert("west", false);
        when(client.probe(any())).thenAnswer(call -> {
            now = west().next();
            return OK;
        });
        service.checkDue();
        assertFalse(west().enabled());
        probe(OK);
        assertTrue(west().enabled());
    }

    @Test
    void successfulAuthenticationResetsTheWindowButAnonymousPassDoesNot() {
        insert("west", true);
        String binding = directory.bindingFor("west");
        service.record("west", binding, false);
        now = now.plusMinutes(30).minusNanos(1_000_000);
        service.record("west", binding, false);
        assertEquals(1, west().strikes());
        now = now.plusNanos(1_000_000);
        service.record("west", binding, false);
        assertEquals(2, west().strikes());
        service.record("west", binding, true);
        assertEquals(0, west().strikes());
        assertNull(west().lastStrike());
        service.record("west", binding, false);
        probe(OK);
        assertEquals(1, west().strikes());
        now = now.plusMinutes(30);
        service.record("west", binding, false);
        now = now.plusMinutes(30);
        assertNotNull(directory.bindingFor("west"));
        service.record("west", binding, false);
        assertNull(directory.bindingFor("west"));
        assertEquals(2, west().row().generation());
        assertEquals(0, west().strikes());
        assertNull(west().lastStrike());
        assertEquals("LOGIN_FAILURE", west().result());
        assertEquals(now.plusDays(7), west().next());
        now = west().next().minusSeconds(1);
        probe(OK);
        assertFalse(west().enabled());
        now = now.plusSeconds(1);
        probe(OK);
        service.record("west", binding, false);
        assertEquals(0, west().strikes());
        assertTrue(west().enabled());
    }

    @Test
    void queuedFeedbackRechecksOwnershipAndDoesNotBlockOrPropagateFailure() {
        insert("west", true);
        var binding = directory.bindingFor("west");
        var tasks = new LinkedBlockingQueue<Runnable>();
        var async = service(mapper, tasks::add);
        async.record("west", binding, false);
        assertEquals(0, west().strikes());
        jdbc.update("UPDATE campus_school SET managed = 0");
        tasks.remove().run();
        assertEquals(0, jdbc.queryForObject("SELECT login_failures FROM campus_school", Integer.class));
        jdbc.update("UPDATE campus_school SET managed = 1, host = 'changed.example.edu.cn'");
        service.record("west", binding, false);
        assertEquals(0, west().strikes());
        var busy = service(mapper, task -> { throw new RejectedExecutionException(); });
        assertDoesNotThrow(() -> busy.record("west", binding, false));
        var broken = mock(SchoolDirectoryMapper.class);
        when(broken.change(anyString(), any())).thenThrow(new IllegalStateException());
        assertDoesNotThrow(() -> service(broken, Runnable::run).record("west", binding, true));
    }
}
