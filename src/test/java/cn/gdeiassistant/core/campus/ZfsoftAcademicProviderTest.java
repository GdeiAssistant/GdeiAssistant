package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.exception.commonexception.FeatureNotEnabledException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.exception.queryexception.NotAvailableConditionException;
import cn.gdeiassistant.common.pojo.document.CustomScheduleDocument;
import cn.gdeiassistant.common.pojo.entity.Schedule;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.pojo.entity.UserCertificateEntity;
import cn.gdeiassistant.common.redis.usercertificate.AdapterSessionCache;
import cn.gdeiassistant.common.redis.usercertificate.AdapterSessionCache.Entry;
import cn.gdeiassistant.common.spi.campus.*;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.grade.repository.GradeDao;
import cn.gdeiassistant.core.gradequery.service.GradeService;
import cn.gdeiassistant.core.schedule.repository.ScheduleDao;
import cn.gdeiassistant.core.schedulequery.service.ScheduleService;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.core.userlogin.service.CampusProperties;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.core.userlogin.service.AdapterAuthProvider;
import cn.gdeiassistant.integration.edu.EduSystemClient;
import cn.gdeiassistant.integration.campusadapter.OkHttpCampusAdapterClient;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ZfsoftAcademicProviderTest extends AcademicProviderContractTest {
    private static final String OWNER = "west:Student01";
    private static final School WEST = new School("west", "west.invalid", 443, true, null, null, null);
    private final UserCertificateService certificates = mock(UserCertificateService.class);
    private final UserDataService data = mock(UserDataService.class);
    private final CampusAdapterClient client = mock(CampusAdapterClient.class);
    private final AdapterSessionCache cache = mock(AdapterSessionCache.class);
    private final EduSystemClient edu = mock(EduSystemClient.class);
    private AdapterAuthProvider auth;
    private CampusProperties properties;

    @Override protected String sessionId() { return "s"; }
    @Override protected String expectedSchoolId() { return "west"; }
    @Override protected AcademicProvider provider() { return at("2026-01-15T00:00:00Z"); }

    private AcademicProvider at(String instant) {
        return new AdapterAcademicProvider("west", auth, Clock.fixed(Instant.parse(instant), ZoneId.of("Asia/Shanghai")));
    }

    private CampusProperties.School school(String host, boolean enabled) {
        return school(host, enabled, List.of("academic", "card"));
    }

    private CampusProperties.School school(String host, boolean enabled, List<String> capabilities) {
        return new CampusProperties.School(host, "zfsoft", enabled, capabilities,
                new CampusProperties.AdapterSchool(host, 443, true, null, null, null));
    }

    private Entry entry(String cookie, Integer year) {
        return new Entry("key", OWNER, properties.bindingFor("west"), cookie, year, cookie + "-version");
    }

    @BeforeEach
    void fixture() throws Exception {
        properties = new CampusProperties("gdei", Map.of("west", school("west.invalid", true),
                "east", school("east.invalid", true), "closed", school("closed.invalid", false),
                "only", school("only.invalid", true, List.of("card")),
                "empty", school("empty.invalid", true, List.of()),
                "absent", school("absent.invalid", true, null)),
                new CampusProperties.Adapters(new CampusProperties.Adapter("https://adapter.invalid", "x".repeat(32), 20000)));
        var encryption = mock(StringEncryptUtils.class);
        when(encryption.isActive()).thenReturn(true);
        auth = new AdapterAuthProvider(properties, client, data, certificates, cache, encryption);
        when(certificates.getUserLoginCertificate("s")).thenReturn(new User(OWNER, "synthetic"));
        when(certificates.academicEnabled(anyString())).thenAnswer(call -> properties.academicEnabled(call.getArgument(0)));
        when(cache.get("s", OWNER, properties.bindingFor("west"))).thenReturn(entry("cookie", 2023));
        when(cache.tryRefresh(eq("s"), any(), anyLong())).thenReturn(true);
        when(cache.save("s", OWNER, properties.bindingFor("west"), "fresh", 2023)).thenReturn(entry("fresh", 2023));
        when(client.login(WEST, "Student01", "synthetic")).thenReturn(new Session("Student01", "fresh", 2023));
        when(client.grades(eq(WEST), any(), anyInt(), eq(1))).thenReturn(List.of(
                new GradeRow("1", "Math", 2.5, "80", 3.125, "Required", 1),
                new GradeRow("2", "Math", 1.0, "90", 3.7, null, 1),
                new GradeRow("3", "Music", 1.0, "Pass", null, null, null)));
        when(client.grades(eq(WEST), any(), anyInt(), eq(2))).thenReturn(List.of(
                new GradeRow("4", "Lab", null, "Pass", 3.0, null, 2)));
        when(client.schedule(eq(WEST), any(), anyInt(), anyInt())).thenReturn(List.of(
                new Course("Math", "Teacher", "Room", 7, 3, 2, List.of(6, 2, 3, 2, 5, 9))));
    }

    @ParameterizedTest
    @CsvSource({"2026-01-31T15:59:59Z,2025,1", "2026-01-31T16:00:00Z,2025,2",
            "2026-07-31T15:59:59Z,2025,2", "2026-07-31T16:00:00Z,2026,1"})
    void campusMidnight(String instant, int year, int term) throws Exception {
        at(instant).fetchStudentSchedule("s");
        verify(client).schedule(WEST, "cookie", year, term);
    }

    @Test
    void weekRunsAndIncompleteRows() throws Exception {
        var runs = provider().fetchStudentSchedule("s").getScheduleList();
        assertThat(runs).extracting(Schedule::getMinScheduleWeek).containsExactly(2, 5, 9);
        assertThat(runs).extracting(Schedule::getMaxScheduleWeek).containsExactly(3, 6, 9);
        for (Schedule s : runs) {
            assertEquals(2, s.getRow());
            assertEquals(6, s.getColumn());
            assertEquals(20, s.getPosition());
            assertEquals(2, s.getScheduleLength());
            assertEquals("Teacher", s.getScheduleTeacher());
            assertEquals("Room", s.getScheduleLocation());
        }
        var w = List.of(1);
        when(client.schedule(any(), any(), anyInt(), anyInt())).thenReturn(List.of(
                new Course(null, null, null, 1, 1, 1, w), new Course("A", null, null, null, 1, 1, w),
                new Course("B", null, null, 1, null, 1, w), new Course("C", null, null, 1, 1, null, w),
                new Course("D", null, null, 1, 1, 1, null), new Course("E", null, null, 1, 1, 1, List.of()),
                new Course("F", null, null, 1, 1, 1, w)));
        assertThat(provider().fetchStudentSchedule("s").getScheduleList()).extracting(Schedule::getPosition).containsExactly(0);
    }

    @Test
    void malformedNumbersBehaveLikeMissingFields() throws Exception {
        var json = (ObjectMapper) ReflectionTestUtils.getField(OkHttpCampusAdapterClient.class, "JSON");
        for (String text : List.of("", "   ", "NaN", "Infinity", "1e999", "--1", "１２", "١٢", "9".repeat(10000))) {
            var rows = json.convertValue(json.readTree("""
                    [{"credit":"%1$s","grade_point":4},{"credit":3,"grade_point":"%1$s","term":"%1$s"},
                     {"credit":"2.5","grade_point":"3.2"}]
                    """.formatted(text)), GradeRow[].class);
            when(client.grades(eq(WEST), any(), anyInt(), eq(1))).thenReturn(List.of(rows));
            var doc = provider().fetchGrades("s", 0);
            var grades = doc.getGradeList().get(0);
            assertThat(grades).hasSize(4);
            assertNull(grades.get(0).getGradeCredit());
            assertEquals("4.0", grades.get(0).getGradeGpa());
            assertEquals("3.0", grades.get(1).getGradeCredit());
            assertNull(grades.get(1).getGradeGpa());
            assertEquals(3.2, doc.getFirstTermGPAList().get(0));
            assertEquals(8.0, doc.getFirstTermIGPList().get(0));

            var courses = json.convertValue(json.readTree("""
                    [{"name":"A","weekday":"%1$s","start_section":1,"section_count":1,"weeks":[1]},
                     {"name":"B","weekday":1,"start_section":"%1$s","section_count":1,"weeks":[1]},
                     {"name":"C","weekday":1,"start_section":1,"section_count":"%1$s","weeks":[1]},
                     {"name":"D","weekday":"2","start_section":1,"section_count":1,"weeks":[1,"%1$s","2"]}]
                    """.formatted(text)), Course[].class);
            when(client.schedule(any(), any(), anyInt(), anyInt())).thenReturn(List.of(courses));
            var schedule = provider().fetchStudentSchedule("s").getScheduleList();
            assertThat(schedule).extracting(Schedule::getScheduleName).containsExactly("D");
            assertEquals(2, schedule.get(0).getMaxScheduleWeek());
        }
    }

    @Test
    void overflowingWeightedGradeDoesNotPoisonOtherRows() throws Exception {
        when(client.grades(eq(WEST), any(), anyInt(), eq(1))).thenReturn(List.of(
                new GradeRow("1", "A", 2.0, null, 3.0, null, 1),
                new GradeRow("2", "B", Double.MAX_VALUE, null, 4.0, null, 1)));
        var doc = provider().fetchGrades("s", 0);
        assertThat(doc.getGradeList().get(0)).hasSize(3);
        assertEquals(3.0, doc.getFirstTermGPAList().get(0));
        assertEquals(6.0, doc.getFirstTermIGPList().get(0));
    }

    @Test
    void yearsAndTermMetricsMatchGdeiRounding() throws Exception {
        assertFalse(provider().usesCache());
        var latest = provider().fetchGrades("s", -1);
        verify(client).grades(WEST, "cookie", 2025, 1);
        verify(client).grades(WEST, "cookie", 2025, 2);
        assertThat(latest.getGradeList().get(2)).extracting(g -> g.getGradeTerm()).containsExactly("1", "1", "1", "2");
        assertEquals("Pass", latest.getGradeList().get(2).get(2).getGradeScore());
        var first = provider().fetchGrades("s", 0);
        verify(client).grades(WEST, "cookie", 2023, 1);
        verify(client).grades(WEST, "cookie", 2023, 2);
        assertThat(first.getGradeList()).hasSize(1);
        for (int index : List.of(-2, 3, Integer.MAX_VALUE)) {
            assertThrows(NotAvailableConditionException.class, () -> provider().fetchGrades("s", index));
        }
        when(certificates.getUserLoginCertificate("g")).thenReturn(new User("legacy"));
        when(certificates.getUserSessionCertificate("g")).thenReturn(new UserCertificateEntity());
        when(edu.fetchGradeListPage(eq("g"), any())).thenReturn(Jsoup.parse(
                "<select id=ddlXN><option>2025-2026</option></select><input name=__VIEWSTATE value=state>"));
        when(edu.fetchGradeByYear(eq("g"), any(), any(), any())).thenReturn(Jsoup.parse("""
                <table class=datelist><tr><th>header</th></tr>
                <tr><td>2025</td><td>1</td><td>1</td><td>Math</td><td></td><td></td><td>2.5</td><td>3.125</td><td>80</td></tr>
                <tr><td>2025</td><td>1</td><td>2</td><td>Math</td><td></td><td></td><td>1</td><td>3.7</td><td>90</td></tr></table>
                """));
        var gdei = new GdeiAcademicProvider(certificates, edu).fetchGrades("g", 0);
        assertEquals(gdei.getFirstTermGPAList(), first.getFirstTermGPAList());
        assertEquals(gdei.getFirstTermIGPList(), first.getFirstTermIGPList());
        assertEquals(0.0, latest.getSecondTermGPAList().get(2));
        assertEquals(0.0, latest.getSecondTermIGPList().get(2));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {1900, 2026, 2027})
    void unavailableCohortNeverGuesses(Integer year) throws Exception {
        when(cache.get("s", OWNER, properties.bindingFor("west"))).thenReturn(entry("cookie", year));
        NotAvailableConditionException failure = assertThrows(NotAvailableConditionException.class,
                () -> provider().fetchGrades("s", -1));
        assertEquals("grade.currentYearUnavailable", failure.messageKey());
        verifyNoInteractions(client);
    }

    @Test
    void expiredSecondTermRestartsOnceAndFailsNormally() throws Exception {
        doThrow(new SessionExpired()).when(client).grades(eq(WEST), any(), eq(2025), eq(2));
        assertThrowsExactly(ServerErrorException.class, () -> provider().fetchGrades("s", -1));
        verify(client).login(WEST, "Student01", "synthetic");
        verify(client).grades(WEST, "fresh", 2025, 1);
        verify(client).grades(WEST, "fresh", 2025, 2);
        verify(cache).release(eq("s"), any());
        verify(certificates, never()).saveUserLoginCertificate(any(), any(), any());
        verifyNoInteractions(data);
    }

    @Test
    void missDoesNotSpendASecondLoginOnExpiry() throws Exception {
        when(cache.get("s", OWNER, properties.bindingFor("west"))).thenReturn(null);
        doThrow(new SessionExpired()).when(client).schedule(any(), any(), anyInt(), anyInt());
        assertThrowsExactly(ServerErrorException.class, () -> provider().fetchStudentSchedule("s"));
        verify(client).login(WEST, "Student01", "synthetic");
        verify(client).schedule(WEST, "fresh", 2025, 1);
        verifyNoMoreInteractions(client);
    }

    @Test
    void waitingReaderReusesConcurrentRefresh() throws Exception {
        when(cache.get("s", OWNER, properties.bindingFor("west"))).thenReturn(entry("cookie", 2023), entry("fresh", 2023));
        doThrow(new SessionExpired()).when(client).schedule(WEST, "cookie", 2025, 1);
        provider().fetchStudentSchedule("s");
        verify(client).schedule(WEST, "fresh", 2025, 1);
        verify(client, never()).login(any(), any(), any());
    }

    @Test
    void reauthenticationRejectsDifferentStudent() throws Exception {
        when(cache.get("s", OWNER, properties.bindingFor("west"))).thenReturn(null);
        when(client.login(any(), any(), any())).thenReturn(new Session("Student02", "other", 2023));
        assertThrows(PasswordIncorrectException.class, () -> provider().fetchStudentSchedule("s"));
        verify(cache, never()).save(any(), any(), any(), any(), any());
        verify(client, never()).schedule(any(), any(), anyInt(), anyInt());
    }

    @Test
    void scopedAcademicRequestDoesNotAuthorizeOtherGuards() throws Exception {
        var grades = mock(GradeDao.class);
        var schedules = mock(ScheduleDao.class);
        var registry = new AcademicProviderRegistry(new DefaultSchoolResolver(certificates, "gdei"),
                List.of(provider(), new GdeiAcademicProvider(certificates, edu)));
        var gradeService = new GradeService(certificates, grades, registry);
        var scheduleService = new ScheduleService(null, certificates, schedules, edu, registry);
        var custom = new CustomScheduleDocument();
        var extra = new Schedule();
        extra.setMinScheduleWeek(1);
        extra.setMaxScheduleWeek(2);
        custom.setScheduleMap(Map.of("extra", extra));
        when(schedules.queryCustomSchedule(OWNER)).thenReturn(custom);
        var request = new MockHttpServletRequest();
        request.setAttribute("user", new User(OWNER));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            assertEquals(2, gradeService.queryGrade("s", null).getYear());
            var result = scheduleService.querySchedule("s", null);
            assertEquals(0, result.getWeek());
            assertThat(result.getScheduleList()).hasSize(4).contains(extra);
            assertTrue(extra.getIsCustom());
            assertThat(scheduleService.querySchedule("s", 3).getScheduleList()).hasSize(1);
            gradeService.updateGradeCache("s");
            scheduleService.updateScheduleCache("s");
            verify(schedules, times(2)).queryCustomSchedule(OWNER);
            verifyNoMoreInteractions(schedules);
            verifyNoInteractions(grades);
            assertThrows(FeatureNotEnabledException.class, LegacyCampus::checkRequest);
            assertThrows(FeatureNotEnabledException.class, () -> registry.forSchool("gdei").fetchGrades("s", 0));
            for (String principal : List.of("west:Student02", "east:Student01", "legacy")) {
                when(certificates.getUserLoginCertificate("s")).thenReturn(new User(principal));
                assertThrows(FeatureNotEnabledException.class, () -> gradeService.queryGrade("s", null));
                assertThrows(FeatureNotEnabledException.class, () -> scheduleService.querySchedule("s", null));
            }
            verifyNoInteractions(edu);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"only", "empty", "absent"})
    void loginOnlySchoolsHaveNoProviderAndRejectAllAcademicEntries(String id) {
        assertTrue(auth.supports(id));
        assertTrue(properties.schools().get(id).capabilities().isEmpty());
        var providers = new AdapterAcademicProvider.Schools(properties, auth).providers();
        var registry = new AcademicProviderRegistry(new DefaultSchoolResolver(certificates, "gdei"), providers);
        assertThrows(IllegalStateException.class, () -> registry.forSchool(id));
        when(certificates.getUserLoginCertificate("s")).thenReturn(new User(id + ":Student01"));
        var grades = new GradeService(certificates, null, registry);
        var schedules = new ScheduleService(null, certificates, null, edu, registry);
        assertThrows(FeatureNotEnabledException.class, () -> grades.queryGrade("s", null));
        assertThrows(FeatureNotEnabledException.class, () -> grades.updateGradeCache("s"));
        assertThrows(FeatureNotEnabledException.class, () -> schedules.querySchedule("s", null));
        assertThrows(FeatureNotEnabledException.class, () -> schedules.updateScheduleCache("s"));
        verifyNoInteractions(client, cache, edu);
    }

    @Test
    void registersOnlyEnabledSchoolsAndRejectsCrossSchoolSession() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource(
                    "test", Map.of("campus.adapters.zfsoft.base-url", "https://adapter.invalid")));
            context.getBeanFactory().registerSingleton("properties", properties);
            context.getBeanFactory().registerSingleton("auth", auth);
            context.getBeanFactory().registerSingleton("resolver", new DefaultSchoolResolver(certificates, "gdei"));
            context.getBeanFactory().registerSingleton("gdei", new GdeiAcademicProvider(certificates, edu));
            context.register(AcademicProviderRegistry.class, AdapterAcademicProvider.Schools.class);
            context.refresh();
            var registry = context.getBean(AcademicProviderRegistry.class);
            assertEquals(List.of("academic"), properties.schools().get("west").capabilities());
            assertEquals("west", registry.forUser(OWNER).schoolId());
            assertEquals("east", registry.forUser("east:Student01").schoolId());
            assertThrows(IllegalStateException.class, () -> registry.forSchool("closed"));
            assertThrows(FeatureNotEnabledException.class, () -> registry.forSchool("east").fetchGrades("s", 0));
            verifyNoInteractions(cache, client, edu);
        }
    }
}
