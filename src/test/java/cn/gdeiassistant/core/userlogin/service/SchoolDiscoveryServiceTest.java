package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.campus.SchoolHealthDatabase;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper;
import cn.gdeiassistant.core.userlogin.service.CampusProperties.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.time.*;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static cn.gdeiassistant.core.userlogin.service.SchoolDiscoveryService.Result.*;
import static cn.gdeiassistant.core.userlogin.service.SchoolWarehouseTest.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SchoolDiscoveryServiceTest {
    private static final String URL = "https://jw.example0.edu.cn/xtgl/login_slogin.html";
    private final SchoolHealthDatabase data = new SchoolHealthDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(data);
    private final SchoolDirectoryMapper mapper = new SchoolDirectoryMapper(data);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-29T00:00:00Z"), ZoneOffset.UTC);
    private SchoolDirectory directory;
    private SchoolDiscoveryService service;

    @BeforeEach
    void setup() {
        data.enableDiscovery();
        var adapter = new Adapter("https://adapter.invalid", "a".repeat(32), 1000);
        var properties = new CampusProperties("gdei", Map.of(
                "aaa", new School("School 48", "zfsoft", false, null,
                        new AdapterSchool("jw.example49.edu.cn", null, true, null, null, null))),
                new Adapters(adapter, adapter, adapter));
        var encryption = mock(StringEncryptUtils.class);
        when(encryption.isActive()).thenReturn(true);
        directory = new SchoolDirectory(properties, new SchoolDirectory.Options(true, 60),
                Optional.of(mapper), Optional.of(encryption), Optional.of(clock));
        service = new SchoolDiscoveryService(mapper, directory, Set.of("School 48"), clock);
    }

    private void sync(int supported) throws Exception {
        service.apply(read(archive(51, supported), directory));
    }

    private String url(int number) {
        return URL.replace("example0", "example" + number);
    }

    @Test
    void weeklyAdmissionIsBoundedAndIdempotentAndReservesIds() throws Exception {
        jdbc.update("INSERT INTO campus_school (school_id, host) VALUES ('aab','other.example.edu.cn')");
        var initial = read(archive(51, 21), directory);
        service.apply(initial);
        service.apply(initial);
        service.sync("http://invalid");
        assertEquals(20, mapper.due(LocalDateTime.of(2026, 12, 29, 0, 0)).size());
        assertEquals(20, jdbc.queryForObject("SELECT COUNT(*) FROM campus_school WHERE origin='warehouse' AND enabled=0", Integer.class));
        assertTrue(mapper.enabledSchools().isEmpty());
        var first = mapper.due(LocalDateTime.now()).get(0);
        assertEquals("aac", first.row().id());
        assertNull(first.next());
        assertNull(first.row().port());
        assertTrue(mapper.discoveryRows().stream().allMatch(r -> r.row().id().matches("[a-z]{3}")));
        var later = new SchoolDiscoveryService(mapper, directory, service.configuredNames(), Clock.offset(clock, Duration.ofDays(8)));
        assertThrows(IOException.class, () -> later.sync("http://invalid"));
        later.apply(initial);
        assertEquals(21, mapper.due(LocalDateTime.now()).size());
        assertEquals(ACCEPTED, service.submit(url(22)));
    }

    @Test
    void conflictingClaimsRemoveOldDomainAndFailedReplacementRollsBack() throws Exception {
        sync(0);
        var files = archive(51, 0);
        files.compute("root/resources/r1/adapters.yaml", (key, text) -> text + "\n  - import_url: https://other.example0.edu.cn/sso");
        var later = new SchoolDiscoveryService(mapper, directory, service.configuredNames(), Clock.offset(clock, Duration.ofDays(8)));
        later.apply(read(files, directory));
        assertNull(mapper.domainName("example0.edu.cn"));
        assertEquals(UNSUPPORTED, service.submit(URL));
        assertThrows(DataAccessException.class, () -> mapper.discovery(last -> {
            mapper.replaceDomains(Map.of("example.edu.cn", "x".repeat(129)), LocalDateTime.now());
            return null;
        }));
        assertEquals("School 1", mapper.domainName("example1.edu.cn"));
    }

    @Test
    void configuredSchoolsAndExistingInstallationsBlockDuplicatesAndOnlyFailedSchoolsMayMove() throws Exception {
        sync(0);
        assertEquals(ALREADY_AVAILABLE, service.submit(url(48)));
        assertEquals(ALREADY_AVAILABLE, service.submit(url(49)));
        assertEquals(UNSUPPORTED, service.submit(url(52)));
        assertEquals(UNSUPPORTED, service.submit(URL + "?" + "x".repeat(512)));
        assertEquals(ACCEPTED, service.submit(URL + "?" + "x".repeat(511 - URL.length())));
        assertEquals(ACCEPTED, service.submit(URL));
        String replacement = URL.replace("jw.", "jw2.");
        jdbc.update("UPDATE campus_school SET probe_failures=2, port=443");
        assertEquals(ACCEPTED, service.submit(replacement));
        assertEquals(1, mapper.discoveryRows().size());
        jdbc.update("UPDATE campus_school SET probe_failures=3");
        assertEquals(ACCEPTED, service.submit(URL));
        assertEquals(1, mapper.discoveryRows().size());
        assertEquals(ACCEPTED, service.submit(replacement));
        assertEquals(2, mapper.discoveryRows().size());
        jdbc.update("UPDATE campus_school SET enabled=1");
        assertEquals(ALREADY_AVAILABLE, service.submit(replacement));
        assertEquals(ALREADY_AVAILABLE, service.submit(URL.replace("jw.", "jw3.")));
    }

    @Test
    void concurrentAdmissionsShareRollingDailyQuota() throws Exception {
        sync(1);
        for (int i = 1; i <= 19; i++) assertEquals(ACCEPTED, service.submit(url(i)));
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> service.submit(url(20)));
            var b = pool.submit(() -> service.submit(url(21)));
            assertEquals(Set.of(ACCEPTED, LIMITED), Set.of(a.get(5, TimeUnit.SECONDS), b.get(5, TimeUnit.SECONDS)));
        } finally {
            pool.shutdownNow();
        }
        assertEquals(21, mapper.discoveryRows().size());
        assertEquals(ACCEPTED, service.submit(url(1)));
        assertEquals(LIMITED, service.submit(url(22)));
        jdbc.update("UPDATE campus_school SET created_at='2020-01-01 00:00:00'");
        assertEquals(ACCEPTED, service.submit(url(22)));
    }

    @Test
    void totalIncludesManualSchoolsAndBothOrigins() throws Exception {
        for (int i = 0; i < 499; i++) {
            jdbc.update("INSERT INTO campus_school (school_id, host) VALUES (?, ?)", "m" + i, "old" + i + ".example.edu.cn");
        }
        sync(4);
        assertEquals(500, mapper.discoveryRows().size());
        assertEquals(LIMITED, service.submit(url(5)));
    }

}
