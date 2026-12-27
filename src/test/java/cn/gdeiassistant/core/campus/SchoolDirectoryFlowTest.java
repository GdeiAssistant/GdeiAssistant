package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.constant.ErrorConstantUtils;
import cn.gdeiassistant.common.constant.SettingConstantUtils;
import cn.gdeiassistant.common.exception.commonexception.FeatureNotEnabledException;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exceptionhandler.GlobalRestExceptionHandler;
import cn.gdeiassistant.common.filter.JwtSessionIdFilter;
import cn.gdeiassistant.common.interceptor.ApiAuthInterceptor;
import cn.gdeiassistant.common.interceptor.RateLimitInterceptor;
import cn.gdeiassistant.common.ratelimit.FakeRateLimitRedis;
import cn.gdeiassistant.common.ratelimit.SlidingWindowRateLimiter;
import cn.gdeiassistant.common.pojo.encryption.AESEncryptConfig;
import cn.gdeiassistant.common.redis.usercertificate.AdapterSessionCache;
import cn.gdeiassistant.common.redis.usercertificate.UserCertificateDaoImpl;
import cn.gdeiassistant.common.spi.campus.AcademicProvider;
import cn.gdeiassistant.common.spi.campus.AcademicProviderRegistry;
import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import cn.gdeiassistant.common.spi.campus.SchoolLoginBinding;
import cn.gdeiassistant.common.tools.utils.JwtUtil;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.gradequery.controller.GradeQueryController;
import cn.gdeiassistant.core.gradequery.service.GradeService;
import cn.gdeiassistant.core.schedule.repository.ScheduleDao;
import cn.gdeiassistant.core.schedulequery.controller.ScheduleQueryController;
import cn.gdeiassistant.core.schedulequery.service.ScheduleService;
import cn.gdeiassistant.core.user.mapper.UserMapper;
import cn.gdeiassistant.core.user.pojo.dto.UserLoginDTO;
import cn.gdeiassistant.core.user.pojo.entity.CampusAccountView;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.core.userlogin.controller.AuthController;
import cn.gdeiassistant.core.userlogin.controller.SchoolController;
import cn.gdeiassistant.core.userlogin.controller.SchoolSubmissionController;
import cn.gdeiassistant.core.userlogin.pojo.dto.SchoolDTO;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper.Row;
import cn.gdeiassistant.core.userlogin.service.*;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient.*;
import cn.gdeiassistant.integration.httpclient.HttpClientUtils;
import cn.gdeiassistant.scheduler.SchoolHealthScheduler;
import cn.gdeiassistant.scheduler.SchoolDiscoveryScheduler;
import com.auth0.jwt.interfaces.Claim;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SchoolDirectoryFlowTest {
    private static final String HOST = "west.example.edu.cn";
    private static final String OWNER = "west:Student01";
    private final MockEnvironment env = new MockEnvironment();
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final AtomicLong now = new AtomicLong();
    private SchoolDirectoryMapper mapper = mock(SchoolDirectoryMapper.class);
    private final StringEncryptUtils encryption = new StringEncryptUtils();
    private final UserDataService data = mock(UserDataService.class);
    private final CampusAdapterClient client = mock(CampusAdapterClient.class);
    private final Map<String, String> state = new HashMap<>();
    private final RedisTemplate<String, String> redis = mock(RedisTemplate.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private SchoolCatalog catalog;
    private UserCertificateService certificates;
    private AcademicProviderRegistry registry;
    private UserLoginService login;
    private SchoolLoginBinding bindings;

    private void start(boolean enabled, boolean encrypt) {
        if (enabled) env.setProperty("campus.directory.enabled", "true");
        if (encrypt) {
            var config = new AESEncryptConfig();
            config.setPrivateKey("synthetic-key");
            encryption.setEncryptConfig(config);
        }
        for (var kind : List.of("zfsoft", "qiangzhi")) {
            env.setProperty("campus.adapters." + kind + ".base-url", "https://adapter.example.edu.cn");
            env.setProperty("campus.adapters." + kind + ".token", kind.repeat(6));
        }
        var clock = mock(Clock.class);
        when(clock.millis()).thenAnswer(call -> now.get());
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenAnswer(call -> state.get(call.getArgument(0)));
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        doAnswer(call -> state.put(call.getArgument(0), call.getArgument(1)))
                .when(values).set(anyString(), anyString(), eq(Duration.ofHours(1)));
        doAnswer(call -> {
            List<String> keys = call.getArgument(1);
            assertThat(state.get(keys.get(0))).contains((String) call.getArgument(2), (String) call.getArgument(3));
            state.put(keys.get(2), call.getArgument(4));
            return 1L;
        }).when(redis).execute(any(RedisScript.class), anyList(), anyString(), anyString(), anyString(), eq("600000"));
        doAnswer(call -> {
            List<String> keys = call.getArgument(1);
            keys.forEach(state::remove);
            return 1L;
        }).when(redis).execute(any(RedisScript.class), anyList());
        context.setEnvironment(env);
        var beans = context.getBeanFactory();
        beans.addBeanPostProcessor(new BeanPostProcessor() {
            @Override public Object postProcessAfterInitialization(Object bean, String name) {
                return bean instanceof CampusAdapterClient ? client : bean;
            }
        });
        beans.registerSingleton("clock", clock);
        beans.registerSingleton("mapper", mapper);
        beans.registerSingleton("encryption", encryption);
        beans.registerSingleton("redisTemplate", redis);
        beans.registerSingleton("json", new ObjectMapper());
        beans.registerSingleton("data", data);
        beans.registerSingleton("userMapper", mock(UserMapper.class));
        beans.registerSingleton("http", mock(HttpClientUtils.class));
        context.register(SchoolDiscoveryScheduler.class, SchoolSubmissionController.class, SchoolHealthScheduler.class,
                SchoolCatalog.class, UserLoginService.class, GdeiCasAuthProvider.class, DemoAccount.class,
                DemoAuthProvider.class, AdapterConfiguration.class, UserCertificateDaoImpl.class, UserCertificateService.class,
                AdapterSessionCache.class, AdapterAcademicProvider.Schools.class, AdapterAcademicProvider.DirectorySchools.class,
                AcademicProviderRegistry.class, DefaultSchoolResolver.class);
        context.refresh();
        catalog = context.getBean(SchoolCatalog.class);
        login = context.getBean(UserLoginService.class);
        registry = context.getBean(AcademicProviderRegistry.class);
        bindings = context.getBean(SchoolLoginBinding.class);
        certificates = context.getBean(UserCertificateService.class);
        verifyNoInteractions(mapper);
    }

    @AfterEach
    void close() {
        context.close();
        encryption.setEncryptConfig(null);
    }

    private Row west(String auth, String host, long generation) {
        return new Row("west", auth, "West", host, null, false, "/edu", null, generation);
    }

    private void publish(Row... rows) {
        doReturn(List.of(rows)).when(mapper).enabledSchools();
        now.addAndGet(60000);
    }

    private static final String SUBMISSIONS = "/api/school-submissions";
    private static final String BODY = """
            {"url":"https://jw.example.edu.cn/xtgl/login_slogin.html?private=ignored"}
            """;

    private MockMvc submissions(FakeRateLimitRedis limits) {
        return MockMvcBuilders.standaloneSetup(context.getBean(SchoolSubmissionController.class))
                .addInterceptors(new RateLimitInterceptor(new SlidingWindowRateLimiter(limits.template)),
                        new ApiAuthInterceptor(List.of())).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"enabled", "health-enabled", "discovery-enabled", "none"})
    void discoveryRequiresAllThreeSwitches(String missing) throws Exception {
        for (String option : List.of("health-enabled", "discovery-enabled")) {
            if (!option.equals(missing)) env.setProperty("campus.directory." + option, "true");
        }
        start(!missing.equals("enabled"), true);
        boolean active = missing.equals("none");
        assertEquals(active, !context.getBeansOfType(SchoolDiscoveryScheduler.class).isEmpty());
        assertEquals(active, !context.getBeansOfType(SchoolDiscoveryService.class).isEmpty());
        var limits = new FakeRateLimitRedis();
        var http = submissions(limits);
        http.perform(get(SUBMISSIONS)).andExpect(status().isOk()).andExpect(jsonPath("$.data").value(active));
        if (!active) {
            http.perform(post(SUBMISSIONS).contentType("application/json").content(BODY))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_ENABLED"));
        } else {
            assertEquals("0 0 3 * * *", SchoolDiscoveryScheduler.class.getMethod("checkDue").getAnnotation(Scheduled.class).cron());
            assertTrue(context.getBean(SchoolDiscoveryScheduler.class).url().startsWith("https://"));
        }
        assertTrue(limits.keys().isEmpty());
        verifyNoInteractions(mapper, client);
    }

    private JdbcTemplate enableSuggestions() {
        env.setProperty("campus.directory.health-enabled", "true");
        env.setProperty("campus.directory.discovery-enabled", "true");
        var source = new SchoolHealthDatabase();
        source.enableDiscovery();
        mapper = spy(new SchoolDirectoryMapper(source));
        start(true, true);
        var jdbc = new JdbcTemplate(source);
        jdbc.update("INSERT INTO campus_school_domain VALUES ('example.edu.cn', 'Example', CURRENT_TIMESTAMP)");
        return jdbc;
    }

    @Test
    void unsupportedSuggestionsShareOneLocalizedError() throws Exception {
        enableSuggestions();
        var limits = new FakeRateLimitRedis();
        var http = submissions(limits);
        for (String input : List.of("{}", "{\"url\":{}}", "{", BODY.replace("example", "other"),
                BODY.replace("private", "x".repeat(512)), BODY.replace("jw.", "vpn."))) {
            limits.advanceMillis(86400000);
            http.perform(post(SUBMISSIONS).contentType("application/json").header("Accept-Language", "en").content(input))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.errorCode").value("SCHOOL_URL_UNSUPPORTED"))
                    .andExpect(jsonPath("$.message").value("This academic system URL is not supported."));
        }
        assertTrue(mapper.discoveryRows().isEmpty());
        verifyNoInteractions(client);
    }

    @Test
    void publicSuggestionsUseTrustedNamesAndOneIpWindowAcrossSessions() throws Exception {
        var jdbc = enableSuggestions();
        var limits = new FakeRateLimitRedis();
        var http = submissions(limits);
        for (int i = 0; i < 2; i++) {
            http.perform(post(SUBMISSIONS).contentType("application/json").content(BODY)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").value("ACCEPTED"));
        }
        assertEquals(1, mapper.discoveryRows().size());
        var stored = mapper.discoveryRows().get(0);
        assertEquals("Example", stored.row().name());
        assertEquals("jw.example.edu.cn", stored.row().host());
        assertTrue(stored.recentStudent());
        jdbc.update("UPDATE campus_school SET enabled=1");
        http.perform(post(SUBMISSIONS).contentType("application/json").content(BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value("ALREADY_AVAILABLE"));
        http.perform(post(SUBMISSIONS).requestAttr("sessionId", "session").contentType("application/json").content(BODY))
                .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "86400"));
        limits.advanceMillis(86400000);
        jdbc.update("INSERT INTO campus_school_domain VALUES ('other.edu.cn', 'Other', CURRENT_TIMESTAMP)");
        for (int i = 0; i < 19; i++) {
            jdbc.update("INSERT INTO campus_school (school_id, host, origin) VALUES (?, ?, 'student')",
                    "s" + i, "other" + i + ".example.edu.cn");
        }
        http.perform(post(SUBMISSIONS).contentType("application/json").content(BODY.replace("example", "other")))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value(429))
                .andExpect(header().exists("Retry-After"));
        verifyNoInteractions(client);
    }

    @Test
    void disabledByDefaultWithoutEncryptionOrQueries() {
        start(false, false);
        assertEquals(60, context.getBean(SchoolDirectory.Options.class).refreshSeconds());
        assertThat(catalog.enabledSchools()).extracting(SchoolDTO::id).containsExactly("gdei");
        assertNull(bindings.bindingFor("west"));
        assertFalse(certificates.academicEnabled("west"));
        assertThrows(IllegalStateException.class, () -> registry.forSchool("west"));
        assertThrows(SchoolCatalog.SchoolNotAvailableException.class, () -> login.resolveClientLogin("west", "Student01"));
        verifyNoInteractions(mapper);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void healthRequiresBothSwitches(boolean directoryEnabled) throws Exception {
        if (!directoryEnabled) env.setProperty("campus.directory.health-enabled", "true");
        start(directoryEnabled, true);
        assertTrue(context.getBeansOfType(SchoolHealthScheduler.class).isEmpty());
        assertTrue(context.getBeansOfType(SchoolHealthService.class).isEmpty());
        assertFalse(context.containsBean("schoolHealthExecutor"));
        if (directoryEnabled) {
            publish(west("zfsoft", HOST, 1));
            when(client.login(any(), any(), any())).thenReturn(new Session("Student01", "cookie", 2024));
            login.userLogin("s", login.resolveClientLogin("west", "Student01"), "synthetic", false);
            verify(mapper).enabledSchools();
        }
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void serviceFailuresDisableAndLaterProbeCannotRestoreTheOldSession() throws Exception {
        env.setProperty("campus.directory.health-enabled", "true");
        env.setProperty("campus.directory.refresh-seconds", "900000");
        var source = new SchoolHealthDatabase();
        mapper = spy(new SchoolDirectoryMapper(source));
        var jdbc = new JdbcTemplate(source);
        jdbc.update("""
                INSERT INTO campus_school (school_id, host, auth, enabled, managed, login_failures)
                VALUES ('west', ?, 'qiangzhi', 1, 1, 2)
                """, HOST);
        start(true, true);
        var scheduler = context.getBean(SchoolHealthScheduler.class);
        assertEquals("0 */10 * * * *", SchoolHealthScheduler.class.getMethod("checkDue").getAnnotation(Scheduled.class).cron());
        var executor = context.getBean("schoolHealthExecutor", ThreadPoolTaskExecutor.class);
        var binding = bindings.bindingFor("west");
        when(client.login(any(), any(), any())).thenReturn(new Session("Student01", "cookie", 2024))
                .thenThrow(new PasswordIncorrectException(), new NetWorkTimeoutException(), new UpstreamChanged(),
                        new UpstreamChanged(), new UpstreamChanged());
        var resolved = login.resolveClientLogin("west", "Student01");
        login.userLogin("s", resolved, "synthetic", false);
        executor.submit(() -> {}).get(5, TimeUnit.SECONDS);
        assertEquals(0, jdbc.queryForObject("SELECT login_failures FROM campus_school", Integer.class));
        assertEquals(OWNER, certificates.getUserLoginCertificate("s").getUsername());
        assertThrows(PasswordIncorrectException.class, () -> login.userLogin("bad", resolved, "x", false));
        assertThrows(NetWorkTimeoutException.class, () -> login.userLogin("down", resolved, "x", false));
        executor.submit(() -> {}).get(5, TimeUnit.SECONDS);
        verify(mapper, times(1)).change(eq("west"), any());
        for (int i = 0; i < 3; i++) {
            now.addAndGet(Duration.ofMinutes(30).toMillis());
            assertThrows(UpstreamChanged.class, () -> login.userLogin("other", resolved, "x", false));
            executor.submit(() -> {}).get(5, TimeUnit.SECONDS);
        }
        assertNull(bindings.bindingFor("west"));
        assertEquals(2, jdbc.queryForObject("SELECT generation FROM campus_school", Integer.class));
        scheduler.checkDue();
        verify(client, never()).probe(any());
        now.addAndGet(Duration.ofDays(7).toMillis());
        when(client.probe(any())).thenReturn(ProbeResult.OK);
        scheduler.checkDue();
        verify(client).probe(new School("west", HOST, 443, true, null, null, null, "encoded"));
        assertNotNull(bindings.bindingFor("west"));
        assertNotEquals(binding, bindings.bindingFor("west"));
        assertNull(certificates.getUserLoginCertificate("s"));
        assertThrows(FeatureNotEnabledException.class, () -> catalog.directoryAdapter("west").read("s", "west",
                (adapter, school, session) -> fail("Old cookies must not be used")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "60"})
    void invalidIntervalOrInactiveEncryptionPreventsStartup(String seconds) {
        env.setProperty("campus.directory.refresh-seconds", seconds);
        var ex = assertThrows(BeansException.class, () -> start(true, !seconds.equals("60")));
        assertThat(ex.getMostSpecificCause()).hasMessageContaining(seconds.equals("60")
                ? "active field encryption" : "refresh-seconds");
        verifyNoInteractions(mapper);
    }

    @ParameterizedTest
    @ValueSource(strings = {"zfsoft", "qiangzhi"})
    void missingTableThenLateAdditionSupportsLoginGradesAndTimetable(String kind) throws Exception {
        when(mapper.enabledSchools()).thenThrow(new IllegalStateException("missing table"));
        start(true, true);
        assertThat(catalog.enabledSchools()).extracting(SchoolDTO::id).containsExactly("gdei");
        assertThrows(TransientDataAccessResourceException.class, () -> registry.forUser(OWNER));
        publish(west(kind, HOST, 1), new Row("aa", "zfsoft", "First", "aa.example.edu.cn", null, true, null, null, 1));
        assertThat(catalog.enabledSchools()).extracting(SchoolDTO::id).containsExactly("gdei", "aa", "west");
        assertEquals(new SchoolDTO("west", "West", List.of("academic"), false, true), catalog.enabledSchools().get(2));
        var target = new School("west", HOST, 80, false, null, null, "/edu", kind.equals("qiangzhi") ? "encoded" : null);
        var auth = catalog.directoryAdapter("west");
        assertTrue(auth.supports("west"));
        assertEquals(kind, auth.authType());
        assertTrue(certificates.academicEnabled("west"));
        when(client.login(target, "Student01", "synthetic")).thenReturn(new Session("Student01", "cookie", 2024));
        login.userLogin("s", login.resolveClientLogin("west", " Student01 "), "synthetic", false);
        assertEquals(OWNER, certificates.getUserLoginCertificate("s").getUsername());
        assertThrows(FeatureNotEnabledException.class, () -> LegacyCampus.checkSession(certificates, "s"));
        assertThrows(SchoolCatalog.SchoolNotAvailableException.class, () -> login.loginWithStoredPrincipal("job", OWNER, "x"));
        assertThat(state.values()).hasSize(2).allMatch(value -> !value.contains("synthetic") && !value.contains("cookie"));
        when(client.grades(eq(target), eq("cookie"), eq(2024), anyInt())).thenReturn(List.of(
                new GradeRow("1", "Math", 2.0, "80", 3.0, "Required", null)));
        when(client.schedule(eq(target), eq("cookie"), anyInt(), anyInt())).thenReturn(List.of(
                new Course("Math", "Teacher", "Room", 2, 3, 2, List.of(1, 2))));
        var grades = new GradeService(certificates, null, registry).queryGrade("s", 0);
        assertEquals("Math", grades.getFirstTermGradeList().get(0).getGradeName());
        assertEquals("Math", grades.getSecondTermGradeList().get(0).getGradeName());
        var timetable = new ScheduleService(null, certificates, mock(ScheduleDao.class), null, registry)
                .querySchedule("s", null);
        assertEquals(0, timetable.getWeek());
        assertEquals("Math", timetable.getScheduleList().get(0).getScheduleName());
        verify(mapper, times(2)).enabledSchools();
    }

    @Test
    void coldFailureIsRetryableAndTheSameSessionWorksAfterRecovery() throws Exception {
        start(true, true);
        var row = west("zfsoft", HOST, 1);
        publish(row);
        var other = context.getAutowireCapableBeanFactory().createBean(SchoolDirectory.class);
        String binding = other.bindingFor("west");
        context.getBean(UserCertificateDaoImpl.class).saveBoundLogin("s", OWNER, "synthetic", binding);
        var cache = context.getBean(AdapterSessionCache.class);
        cache.save("s", OWNER, binding, "cookie", 2024);
        var saved = Map.copyOf(state);
        assertEquals(2, saved.size());

        var account = new CampusAccountView();
        account.setStatus("ACTIVE");
        when(context.getBean(UserMapper.class).selectUser(OWNER)).thenReturn(account);
        var jwt = mock(JwtUtil.class);
        var claim = mock(Claim.class);
        when(claim.asString()).thenReturn("s");
        when(jwt.verifyAndParse("synthetic")).thenReturn(Map.of("sessionId", claim));
        var throttle = mock(LoginThrottle.class);
        var auth = new AuthController(null, login, certificates, jwt, null, data, throttle);
        var http = MockMvcBuilders.standaloneSetup(auth, new SchoolController(catalog))
                .addFilters(new JwtSessionIdFilter(jwt, certificates))
                .addInterceptors(new ApiAuthInterceptor(List.of(SettingConstantUtils.LOGIN_INTERCEPTOR_EXCEPTION_LIST)))
                .build();
        doThrow(new IllegalStateException("missing table")).when(mapper).enabledSchools();
        http.perform(get("/api/auth/validate").header("Authorization", "Bearer synthetic"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(ErrorConstantUtils.INTERNAL_SERVER_ERROR));
        http.perform(post("/api/auth/login").contentType("application/json").content("""
                {"schoolId":"west","username":"Student01","password":"synthetic"}
                """)).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(ErrorConstantUtils.INTERNAL_SERVER_ERROR));
        http.perform(get("/api/schools").header("Authorization", "Bearer synthetic"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value("gdei"));
        assertEquals("gdei", login.resolveClientLogin("gdei", "Student01").effectiveSchool());
        assertThrows(SchoolCatalog.SchoolNotAvailableException.class, () -> login.resolveClientLogin("demo", "Student01"));
        verifyNoInteractions(throttle, client);
        assertEquals(saved, state);
        publish(row);
        http.perform(get("/api/auth/validate").header("Authorization", "Bearer synthetic"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        assertEquals(OWNER, certificates.getUserLoginCertificate("s").getUsername());
        assertEquals("cookie", cache.get("s", OWNER, bindings.bindingFor("west")).cookies());
        assertEquals(saved, state);
        verify(mapper, times(3)).enabledSchools();
    }

    @ParameterizedTest
    @ValueSource(strings = {"disabled", "generation", "host", "auth"})
    void changesRejectTheSessionWithoutDeletingEitherCredential(String change) throws Exception {
        start(true, true);
        publish(west("zfsoft", HOST, 1));
        var auth = catalog.directoryAdapter("west");
        String binding = bindings.bindingFor("west");
        when(client.login(any(), any(), any())).thenReturn(new Session("Student01", "cookie", 2024));
        login.userLogin("s", login.resolveClientLogin("west", "Student01"), "synthetic", false);
        assertEquals(2, state.size());
        var saved = Map.copyOf(state);
        switch (change) {
            case "generation" -> publish(west("zfsoft", HOST, 2));
            case "host" -> publish(west("zfsoft", "new.example.edu.cn", 1));
            case "auth" -> publish(west("qiangzhi", HOST, 1));
            default -> publish();
        }
        assertNull(certificates.getUserLoginCertificate("s"));
        assertNotEquals(binding, bindings.bindingFor("west"));
        assertEquals(saved, state);
        assertThrows(FeatureNotEnabledException.class, () -> auth.read("s", "west",
                (adapter, school, session) -> fail("Old credentials must not be used")));
        assertEquals(saved, state);
        if (change.equals("disabled")) {
            assertFalse(auth.supports("west"));
            assertFalse(certificates.academicEnabled("west"));
            assertThat(catalog.enabledSchools()).extracting(SchoolDTO::id).containsExactly("gdei");
            assertThrows(IllegalStateException.class, () -> registry.forUser(OWNER));
            assertThrows(SchoolCatalog.SchoolNotAvailableException.class, () -> login.resolveClientLogin("west", "Student01"));
        }
        if (change.equals("auth")) {
            assertFalse(auth.supports("west"));
            assertEquals("qiangzhi", ((AdapterAcademicProvider) registry.forUser(OWNER)).auth().authType());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void changesDuringThrottleAndUpstreamLoginNeverRebindOrCountAsPasswordErrors(boolean rejected) throws Exception {
        start(true, true);
        publish(west("zfsoft", HOST, 1));
        var resolved = login.resolveClientLogin("west", "Student01");
        publish(west("zfsoft", HOST, 2));
        assertThrows(SchoolCatalog.SchoolNotAvailableException.class, () -> login.userLogin("s", resolved, "x", false));
        verifyNoInteractions(client);
        when(client.login(any(), any(), any())).thenAnswer(call -> {
            publish(west("zfsoft", "new.example.edu.cn", 2));
            if (rejected) throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
            return new Session("Student01", "cookie", 2024);
        });
        var throttle = mock(LoginThrottle.class);
        var controller = new AuthController(null, login, certificates, null, null, data, throttle);
        var dto = new UserLoginDTO();
        dto.setSchoolId("west");
        dto.setUsername("Student01");
        dto.setPassword("synthetic");
        var response = new MockHttpServletResponse();
        assertEquals("SCHOOL_NOT_AVAILABLE", controller.login(dto, null, response).getErrorCode());
        assertEquals(400, response.getStatus());
        verify(throttle).retryAfterSeconds(OWNER);
        verifyNoMoreInteractions(throttle);
        verifyNoInteractions(data);
        assertThat(state).isEmpty();
    }

    @Test
    void withdrawalAfterEligibilityReturnsFeatureNotEnabledForReadsAndUpdates() throws Exception {
        start(true, true);
        var row = west("zfsoft", HOST, 1);
        publish(row);
        when(client.login(any(), any(), any())).thenReturn(new Session("Student01", "cookie", 2024));
        login.userLogin("s", login.resolveClientLogin("west", "Student01"), "synthetic", false);
        var sessions = spy(certificates);
        doAnswer(call -> {
            assertEquals(true, call.callRealMethod());
            publish();
            return true;
        }).when(sessions).academicEnabled("west");
        var grades = new GradeQueryController(new GradeService(sessions, null, registry));
        var schedule = new ScheduleQueryController(new ScheduleService(null, sessions, null, null, registry), null);
        var http = MockMvcBuilders.standaloneSetup(grades, schedule)
                .setControllerAdvice(new GlobalRestExceptionHandler()).build();
        for (var request : List.of(get("/api/grade"), get("/api/schedule"),
                post("/api/grade/update"), post("/api/schedule/update"))) {
            publish(row);
            http.perform(request.requestAttr("sessionId", "s")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_ENABLED"));
        }
        verify(sessions, times(4)).academicEnabled("west");
    }

    @Test
    void generationChangeDuringRefreshDoesNotSaveNewCookies() throws Exception {
        start(true, true);
        publish(west("zfsoft", HOST, 1));
        when(client.login(any(), any(), any())).thenReturn(new Session("Student01", "cookie", 2024)).thenAnswer(call -> {
            publish(west("zfsoft", HOST, 2));
            return new Session("Student01", "fresh", 2024);
        });
        login.userLogin("s", login.resolveClientLogin("west", "Student01"), "synthetic", false);
        state.values().removeIf(v -> v.startsWith("v1:"));
        assertEquals(1, state.size());
        assertThrows(FeatureNotEnabledException.class, () -> registry.forUser(OWNER).fetchStudentSchedule("s"));
        assertEquals(1, state.size());
        assertNull(certificates.getUserLoginCertificate("s"));
    }

    @Test
    void configuredSchoolsKeepTheirOrderAndBindingAcrossRefreshes() throws Exception {
        env.setProperty("campus.schools.gdei.auth", "gdei-cas");
        env.setProperty("campus.schools.gdei.enabled", "true");
        env.setProperty("campus.schools.west.auth", "zfsoft");
        env.setProperty("campus.schools.west.enabled", "true");
        env.setProperty("campus.schools.west.zfsoft.host", HOST);
        env.setProperty("campus.directory.refresh-seconds", "2");
        start(true, true);
        var configured = context.getBean(CampusProperties.class);
        var initial = catalog.enabledSchools();
        assertThat(initial).extracting(SchoolDTO::id).containsExactlyElementsOf(configured.schools().keySet());
        when(mapper.enabledSchools()).thenReturn(List.of(west("qiangzhi", HOST, 7),
                new Row("aa", "zfsoft", "First", "aa.example.edu.cn", null, true, null, null, 1)));
        now.set(1999);
        assertEquals(initial, catalog.enabledSchools());
        now.incrementAndGet();
        assertThat(catalog.enabledSchools()).startsWith(initial.toArray(SchoolDTO[]::new)).hasSize(3);
        assertEquals(configured.bindingFor("west"), bindings.bindingFor("west"));
        assertFalse(certificates.academicEnabled("west"));
        assertEquals(OWNER, login.resolveClientLogin("west", "Student01").principal());
        assertThrows(IllegalStateException.class, () -> registry.forUser(OWNER));

        context.getBean(UserCertificateDaoImpl.class).saveBoundLogin("s", OWNER, "synthetic", "old");
        context.getBean(AdapterSessionCache.class).save("s", OWNER, "old", "cookie", 2024);
        assertEquals(2, state.size());
        assertNull(certificates.getUserLoginCertificate("s"));
        assertThat(state).isEmpty();
    }

    @Test
    void dynamicAndStaticProvidersCannotBothClaimAnId() {
        var other = mock(AcademicProvider.class);
        when(other.schoolId()).thenReturn("west");
        context.getBeanFactory().registerSingleton("other", other);
        start(true, true);
        publish(west("zfsoft", HOST, 1));
        assertThat(assertThrows(IllegalStateException.class, () -> registry.forUser(OWNER)))
                .hasMessageContaining("Duplicate academic provider");
        assertThat(assertThrows(IllegalStateException.class, () -> registry.forEligibleUser(OWNER)))
                .hasMessageContaining("Duplicate academic provider");
    }
}
