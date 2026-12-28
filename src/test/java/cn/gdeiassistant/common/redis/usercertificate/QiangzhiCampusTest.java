package cn.gdeiassistant.common.redis.usercertificate;

import cn.gdeiassistant.common.exception.commonexception.FeatureNotEnabledException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.queryexception.NotAvailableConditionException;
import cn.gdeiassistant.common.pojo.encryption.AESEncryptConfig;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.campus.AcademicProviderContractTest;
import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.campus.AdapterAcademicProvider;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.core.userlogin.service.*;
import cn.gdeiassistant.integration.campusadapter.AdapterKind;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.gdeiassistant.common.redis.usercertificate.AdapterSessionCache.*;
import static cn.gdeiassistant.common.redis.usercertificate.UserCertificateDaoImpl.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class QiangzhiCampusTest extends AcademicProviderContractTest {
    private static final String OWNER = "north:Student01";
    private static final School NORTH = new School("north", "north.invalid", 8443, true, "captcha", "/login", "/edu", "sess");
    private static final List<String> KEYS = List.of(loginKey("s"), userIndexKey(OWNER), key("s"));
    private final Map<String, String> state = new HashMap<>();
    private final RedisTemplate<String, String> redis = mock(RedisTemplate.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final AdapterSessionCache cache = new AdapterSessionCache(redis);
    private final StringEncryptUtils encryption = new StringEncryptUtils();
    private final CampusAdapterClient client = mock(CampusAdapterClient.class);
    private final UserDataService data = mock(UserDataService.class);
    private final CampusProperties campus = campus("sess", "north.invalid");
    private final String binding = campus.bindingFor("north");
    private final UserCertificateService certificates = certificates(campus);
    private AdapterAuthProvider auth;
    private UserLoginService login;

    private static CampusProperties campus(String variant, String host) {
        var connection = new CampusProperties.AdapterSchool(host, 8443, true, "captcha", "/login", "/edu", variant);
        return new CampusProperties("gdei", Map.of(
                "gdei", new CampusProperties.School("Default", "gdei-cas", true, null),
                "north", new CampusProperties.School("North", "qiangzhi", true, List.of("academic"), null, connection, null, true),
                "only", new CampusProperties.School("Only", "qiangzhi", true, null, null, connection, null, false)),
                new CampusProperties.Adapters(null, new CampusProperties.Adapter("https://adapter.invalid", "q".repeat(32), 1234), null));
    }

    private UserCertificateService certificates(CampusProperties properties) {
        var dao = new UserCertificateDaoImpl(new ObjectMapper(), redis, properties);
        return new UserCertificateService(null, null, dao, null, null, null);
    }

    @Override protected String sessionId() { return "s"; }
    @Override protected String expectedSchoolId() { return "north"; }
    @Override protected AdapterAcademicProvider provider() {
        return new AdapterAcademicProvider("north", auth, Clock.fixed(Instant.parse("2026-03-01T00:00:00Z"), ZoneOffset.UTC));
    }

    @BeforeEach
    void setup() throws Exception {
        var config = new AESEncryptConfig();
        config.setPrivateKey("synthetic-key");
        encryption.setEncryptConfig(config);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenAnswer(call -> state.get(call.getArgument(0)));
        doAnswer(call -> state.put(call.getArgument(0), call.getArgument(1)))
                .when(values).set(anyString(), anyString(), eq(Duration.ofHours(1)));
        when(redis.execute(eq(SAVE), eq(KEYS), eq(OWNER), eq(binding), anyString(), eq("600000"))).thenAnswer(call -> {
            state.put(key("s"), call.getArgument(4));
            return 1L;
        });
        auth = new AdapterAuthProvider(AdapterKind.QIANGZHI, campus, client, data, certificates, cache, encryption);
        var demo = new DemoAccount(new MockEnvironment(), false, "", "");
        login = new UserLoginService(new SchoolCatalog(campus, demo,
                List.of(auth, new GdeiCasAuthProvider(certificates, data))), demo);
        when(client.login(NORTH, "Student01", "synthetic")).thenReturn(new Session("Student01", "private-cookie", 2024));
        login.userLogin("s", login.resolveClientLogin("north", " Student01 "), "synthetic", false);
        when(client.grades(eq(NORTH), anyString(), eq(2025), anyInt())).thenReturn(List.of(
                new GradeRow("1", "Math", 2.0, "80", 3.0, "Required", null)));
        when(client.schedule(NORTH, "private-cookie", 2025, 2)).thenReturn(List.of(
                new Course("Math", "Teacher", "Room", 2, 3, 2, List.of(1, 2, 4))));
    }

    @AfterEach
    void clear() {
        encryption.setEncryptConfig(null);
    }

    @Test
    void scopedLoginUsesRawUsernameAndEncryptedBoundSession() throws Exception {
        verify(client).login(NORTH, "Student01", "synthetic");
        verify(data).syncUserData(new User(OWNER, "synthetic"), false);
        assertThat(binding).matches("qiangzhi:[0-9a-f]{64}");
        assertThat(state.get(loginKey("s"))).contains(OWNER, binding).doesNotContain("synthetic", NORTH.host());
        assertThat(state.get(key("s"))).startsWith("v1:").doesNotContain("private-cookie", OWNER, binding);
        assertNull(cache.get("s", "only:Student01", binding));
        assertNull(cache.get("s", OWNER, campus("encoded", NORTH.host()).bindingFor("north")));
        assertEquals("private-cookie", cache.get("s", OWNER, binding).cookies());
        assertEquals(3.0, provider().fetchGrades("s", -1).getFirstTermGPAList().get(1));
        verify(client).grades(NORTH, "private-cookie", 2025, 1);
        verify(client).grades(NORTH, "private-cookie", 2025, 2);
        assertThat(provider().fetchStudentSchedule("s").getScheduleList()).hasSize(2);
        verify(client).schedule(NORTH, "private-cookie", 2025, 2);
        verifyNoMoreInteractions(client);
        var error = assertThrows(NotAvailableConditionException.class, () -> provider().fetchGrades("s", 2));
        assertEquals("grade.currentYearUnavailable", error.messageKey());
    }

    @ParameterizedTest
    @ValueSource(strings = {"variant", "host", "expired"})
    void changedOriginRevokesLoginBeforeRefresh(String change) {
        if (change.equals("expired")) state.remove(key("s"));
        var updated = change.equals("host") ? campus("sess", "new.invalid") : campus("encoded", NORTH.host());
        assertEquals(campus(null, NORTH.host()).bindingFor("north"), campus("encoded", NORTH.host()).bindingFor("north"));
        var sessions = certificates(updated);
        var changed = new AdapterAuthProvider(AdapterKind.QIANGZHI, updated, client, data, sessions, cache, encryption);
        clearInvocations(client);
        assertThrows(FeatureNotEnabledException.class, () -> changed.read("s", "north",
                (adapter, school, session) -> adapter.schedule(school, session.cookies(), 2025, 2)));
        verify(redis).execute(DELETE_KEY_AND_UNINDEX_SCRIPT, KEYS);
        verifyNoInteractions(client);
    }

    @Test
    void expiredSecondTermRefreshesWithTheConfiguredTimeoutAndRestarts() throws Exception {
        when(values.setIfAbsent(eq("refresh:" + key("s")), anyString(), eq(Duration.ofMillis(6234)))).thenReturn(true);
        when(client.login(NORTH, "Student01", "synthetic")).thenReturn(new Session("Student01", "fresh", 2024));
        doThrow(new SessionExpired()).when(client).grades(NORTH, "private-cookie", 2025, 2);
        provider().fetchGrades("s", -1);
        verify(client, times(2)).login(NORTH, "Student01", "synthetic");
        verify(client).grades(NORTH, "fresh", 2025, 1);
        verify(client).grades(NORTH, "fresh", 2025, 2);
        assertEquals("fresh", cache.get("s", OWNER, binding).cookies());
    }

    @Test
    void scopedRequestDoesNotAuthorizeLegacyOrAnotherOwner() throws Exception {
        var request = new MockHttpServletRequest();
        request.setAttribute("user", new User(OWNER));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            provider().fetchStudentSchedule("s");
            assertThrows(FeatureNotEnabledException.class, LegacyCampus::checkRequest);
            request.setAttribute("user", new User("north:Student02"));
            assertThrows(FeatureNotEnabledException.class, () -> provider().fetchGrades("s", -1));
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void loginOnlySchoolNeverCachesCookiesOrEnablesAcademicReads() throws Exception {
        when(client.login(any(), eq("Student01"), eq("synthetic"))).thenReturn(new Session("Student01", "other", null));
        login.userLogin("other", login.resolveClientLogin("only", "Student01"), "synthetic", false);
        assertEquals("only:Student01", certificates.getUserLoginCertificate("other").getUsername());
        assertFalse(state.containsKey(key("other")));
        assertThrows(FeatureNotEnabledException.class, () -> auth.read("other", "only",
                (adapter, school, session) -> adapter.schedule(school, session.cookies(), 2025, 2)));
    }

    @Test
    void nonCanonicalIdentityCannotWriteAnotherLogin() throws Exception {
        clearInvocations(data, redis);
        when(client.login(NORTH, "Student01", "synthetic")).thenReturn(new Session("Student02", "other", 2024));
        assertThrows(PasswordIncorrectException.class,
                () -> login.userLogin("other", login.resolveClientLogin("north", "Student01"), "synthetic", true));
        verifyNoInteractions(data, redis);
    }
}
